package cityexplorer.viewmodel;

import cityexplorer.model.City;
import cityexplorer.model.CityApi;
import cityexplorer.model.FileStore;
import cityexplorer.model.Weather;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.prefs.Preferences;

/**
 * The state and the logic of the main window (the "VM" in MVVM).
 * It knows nothing about buttons or lists: the view binds its controls to these properties.
 */
public class MainViewModel {

	private final CityApi api = new CityApi();
	private final FileStore fileStore = new FileStore();
	private final ResourceBundle resources;
	private final Preferences prefs = Preferences.userRoot().node("cityexplorer");

	// Inputs (bound to the text fields and the spinner)
	private final StringProperty searchText = new SimpleStringProperty("");
	private final StringProperty countryCode = new SimpleStringProperty("");
	private final StringProperty minPopulation = new SimpleStringProperty("");
	private final ObjectProperty<Integer> maxResults = new SimpleObjectProperty<>(10);

	// Validation messages ("" = the input is valid)
	private final StringProperty countryCodeError = new SimpleStringProperty("");
	private final StringProperty minPopulationError = new SimpleStringProperty("");

	// Outputs (shown by the view)
	private final ObservableList<City> results = FXCollections.observableArrayList();
	private final ObservableList<City> bookmarks = FXCollections.observableArrayList();
	private final ObjectProperty<City> selectedCity = new SimpleObjectProperty<>();
	private final StringProperty weatherText = new SimpleStringProperty("");
	private final BooleanProperty loading = new SimpleBooleanProperty(false);
	private final StringProperty bannerText = new SimpleStringProperty("");   // offline notice, "" = hidden
	private final StringProperty statusText = new SimpleStringProperty("");
	private final BooleanProperty statusIsError = new SimpleBooleanProperty(false);
	private final StringProperty alertMessage = new SimpleStringProperty(""); // the view shows it in a dialog
	private final BooleanBinding selectedIsBookmarked;

	/** Waits 400 ms after the last key press before searching (debounce). */
	private final PauseTransition debounce = new PauseTransition(Duration.millis(400));
	private CompletableFuture<List<City>> currentSearch;
	private CompletableFuture<Weather> currentWeather;
	/**
	 * Every new request gets a higher number. An answer whose number is not the latest one is ignored,
	 * so a slow old answer can never overwrite newer results.
	 */
	private int searchCounter = 0;
	private int weatherCounter = 0;

	public MainViewModel(ResourceBundle resources) {
		this.resources = resources;

		// True when the selected city is among the bookmarks; recalculated when either of them changes
		selectedIsBookmarked = Bindings.createBooleanBinding(
				() -> isBookmarked(selectedCity.get()), selectedCity, bookmarks);

		// The timer finished (the user stopped typing): search
		debounce.setOnFinished(event -> search());

		// Any change of an input: check it immediately, then restart the timer
		ChangeListener<Object> inputChanged = (observable, oldValue, newValue) -> {
			validate();
			debounce.playFromStart();
		};
		searchText.addListener(inputChanged);
		countryCode.addListener(inputChanged);
		minPopulation.addListener(inputChanged);
		maxResults.addListener(inputChanged);

		// Restore the state of the last session (this also starts the last search again)
		bookmarks.setAll(fileStore.loadBookmarks());
		searchText.set(prefs.get("searchText", ""));
		countryCode.set(prefs.get("countryCode", ""));
		minPopulation.set(prefs.get("minPopulation", ""));
		maxResults.set(prefs.getInt("maxResults", 10));
		setStatus(resources.getString("city.status.hint"), false);
	}

	// 1. Search

	/** Runs when the user stopped typing for 400 ms. */
	private void search() {
		// A new search makes every older request out of date: stop it and ignore its answer
		searchCounter++;
		if (currentSearch != null) {
			currentSearch.cancel(true);
		}
		int requestId = searchCounter;

		if (!validate()) {
			loading.set(false);
			return; // the messages are already shown under the fields
		}
		String text = searchText.get().trim();
		if (text.length() < 2) {
			results.clear();
			loading.set(false);
			setStatus(resources.getString("city.status.typeMore"), false);
			return;
		}

		String code = countryCode.get().trim().toUpperCase();
		long minPop = parseMinPopulation();

		loading.set(true);
		setStatus(resources.getString("city.status.searching"), false);

		// Asynchronous request: the answer arrives on a background thread,
		// so Platform.runLater() moves the work to the JavaFX Application Thread
		currentSearch = api.searchCities(text, maxResults.get(), code);
		currentSearch
				.thenAccept(cities -> Platform.runLater(() -> handleSearchSuccess(requestId, cities, minPop)))
				.exceptionally(ex -> {
					Platform.runLater(() -> handleSearchError(requestId, ex, text, code, minPop));
					return null;
				});
	}

	private void handleSearchSuccess(int requestId, List<City> cities, long minPop) {
		if (requestId != searchCounter) {
			return; // an old answer: a newer search has started since then
		}
		loading.set(false);
		bannerText.set("");
		showResults(cities, minPop);
		setStatus(String.format(resources.getString("city.status.found"), results.size()), false);
	}

	/** No connection or timeout: use the sample cities. Other errors: show a friendly message. */
	private void handleSearchError(int requestId, Throwable ex, String text, String code, long minPop) {
		if (requestId != searchCounter) {
			return; // an old (or cancelled) request: ignore it
		}
		loading.set(false);
		String key = CityApi.errorKey(ex);
		if (CityApi.isConnectionProblem(key)) {
			bannerText.set(resources.getString(key));
			showResults(api.sampleCities(text, code), minPop);
			setStatus(String.format(resources.getString("city.status.offline"), results.size()), false);
		} else {
			bannerText.set("");
			results.clear();
			showError(resources.getString(key));
		}
	}

	/** Puts the cities into the list, keeping only those with enough inhabitants. */
	private void showResults(List<City> cities, long minPop) {
		results.setAll(cities.stream()
				.filter(city -> city.population() >= minPop)
				.toList());
	}

	// 2. Validation

	/** Checks the filter fields and sets the error messages. Returns true when everything is valid. */
	private boolean validate() {
		String code = countryCode.get().trim();
		boolean codeOk = code.isEmpty() || code.matches("[A-Za-z]{2}"); // empty or exactly 2 letters
		countryCodeError.set(codeOk ? "" : resources.getString("city.validation.countryCode"));

		String population = minPopulation.get().trim();
		boolean populationOk = population.isEmpty() || population.matches("\\d{1,10}"); // whole number >= 0
		minPopulationError.set(populationOk ? "" : resources.getString("city.validation.minPopulation"));

		return codeOk && populationOk;
	}

	private long parseMinPopulation() {
		String population = minPopulation.get().trim();
		return population.isEmpty() ? 0 : Long.parseLong(population);
	}

	// 3. Details

	/** Called by the view when the user selects a city in one of the lists. */
	public void selectCity(City city) {
		selectedCity.set(city);
		loadWeather(city);
	}

	/** Loads the current weather of the city in the background (the same pattern as the search). */
	private void loadWeather(City city) {
		weatherCounter++;
		if (currentWeather != null) {
			currentWeather.cancel(true);
		}
		int requestId = weatherCounter;
		weatherText.set(resources.getString("city.weather.loading"));

		currentWeather = api.currentWeather(city);
		currentWeather
				.thenAccept(weather -> Platform.runLater(() -> {
					if (requestId == weatherCounter) {
						weatherText.set(String.format(resources.getString("city.weather.value"),
								weather.temperature(), weather.windSpeed(), describe(weather.code())));
					}
				}))
				.exceptionally(ex -> {
					Platform.runLater(() -> {
						if (requestId == weatherCounter) {
							weatherText.set(resources.getString("city.weather.error"));
						}
					});
					return null;
				});
	}

	/** Turns a WMO weather code into a word, for example 61 -> "rain". */
	private String describe(int code) {
		String key;
		if (code == 0) {
			key = "city.weather.clear";
		} else if (code <= 3) {
			key = "city.weather.cloudy";
		} else if (code <= 48) {
			key = "city.weather.fog";
		} else if (code <= 67) {
			key = "city.weather.rain";
		} else if (code <= 77) {
			key = "city.weather.snow";
		} else if (code <= 82) {
			key = "city.weather.showers";
		} else if (code <= 86) {
			key = "city.weather.snow";
		} else {
			key = "city.weather.storm";
		}
		return resources.getString(key);
	}

	// 4. Bookmarks and export

	public void toggleBookmark() {
		City city = selectedCity.get();
		if (city == null) {
			return;
		}
		if (isBookmarked(city)) {
			bookmarks.removeIf(bookmark -> bookmark.id() == city.id());
		} else {
			bookmarks.add(city);
		}
		saveBookmarks();
	}

	private boolean isBookmarked(City city) {
		return city != null && bookmarks.stream().anyMatch(bookmark -> bookmark.id() == city.id());
	}

	private void saveBookmarks() {
		try {
			fileStore.saveBookmarks(bookmarks);
		} catch (IOException e) {
			showError(resources.getString("city.error.bookmarks"));
		}
	}

	/** Writes the current results to a CSV file. */
	public void exportResults(Path target) {
		try {
			FileStore.exportCsv(results, target);
			setStatus(String.format(resources.getString("city.status.exported"), results.size(), target.getFileName()), false);
		} catch (IOException e) {
			showError(resources.getString("city.error.export"));
		}
	}

	// 5. Shutdown

	/** Called when the window closes: stop everything that is running and save the state. */
	public void shutdown() {
		debounce.stop();
		if (currentSearch != null) {
			currentSearch.cancel(true);
		}
		if (currentWeather != null) {
			currentWeather.cancel(true);
		}
		api.close();

		prefs.put("searchText", searchText.get());
		prefs.put("countryCode", countryCode.get());
		prefs.put("minPopulation", minPopulation.get());
		prefs.putInt("maxResults", maxResults.get());
		saveBookmarks();
	}

	private void setStatus(String text, boolean isError) {
		statusText.set(text);
		statusIsError.set(isError);
	}

	/** Shows the error in the status bar and asks the view to open an error dialog. */
	private void showError(String text) {
		setStatus(text, true);
		alertMessage.set("");   // first empty, so the same message twice in a row is still a change
		alertMessage.set(text);
	}

	// Getters for the view

	public StringProperty searchTextProperty() { return searchText; }
	public StringProperty countryCodeProperty() { return countryCode; }
	public StringProperty minPopulationProperty() { return minPopulation; }
	public ObjectProperty<Integer> maxResultsProperty() { return maxResults; }
	public StringProperty countryCodeErrorProperty() { return countryCodeError; }
	public StringProperty minPopulationErrorProperty() { return minPopulationError; }
	public ObservableList<City> getResults() { return results; }
	public ObservableList<City> getBookmarks() { return bookmarks; }
	public ObjectProperty<City> selectedCityProperty() { return selectedCity; }
	public StringProperty weatherTextProperty() { return weatherText; }
	public BooleanProperty loadingProperty() { return loading; }
	public StringProperty bannerTextProperty() { return bannerText; }
	public StringProperty statusTextProperty() { return statusText; }
	public BooleanProperty statusIsErrorProperty() { return statusIsError; }
	public StringProperty alertMessageProperty() { return alertMessage; }
	public BooleanBinding selectedIsBookmarkedProperty() { return selectedIsBookmarked; }
}
