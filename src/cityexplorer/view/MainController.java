package cityexplorer.view;

import cityexplorer.model.City;
import cityexplorer.viewmodel.MainViewModel;
import javafx.beans.binding.Bindings;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;

import java.io.File;
import java.net.URL;
import java.util.ResourceBundle;

/**
 * The view part of MVVM: connects the controls of cityexplorer.fxml to the MainViewModel.
 * It only binds, forwards clicks and displays data; the logic is in the ViewModel.
 */
public class MainController implements Initializable {

	/** CSS pseudo-classes: cityexplorer.css draws ":invalid" fields and ":error" status texts red. */
	private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
	private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

	@FXML private TextField searchField;
	@FXML private ProgressIndicator loadingIndicator;
	@FXML private TextField countryField;
	@FXML private Label countryError;
	@FXML private TextField populationField;
	@FXML private Label populationError;
	@FXML private Spinner<Integer> countSpinner;
	@FXML private Button exportBtn;
	@FXML private Label offlineBanner;
	@FXML private ListView<City> resultList;
	@FXML private ListView<City> bookmarkList;
	@FXML private Label detailsPlaceholder;
	@FXML private ScrollPane detailsPane;
	@FXML private ImageView flagView;
	@FXML private Label nameLabel;
	@FXML private Label countryLabel;
	@FXML private Label regionLabel;
	@FXML private Label populationLabel;
	@FXML private Label coordinatesLabel;
	@FXML private Label elevationLabel;
	@FXML private Label timezoneLabel;
	@FXML private Label weatherLabel;
	@FXML private Button bookmarkBtn;
	@FXML private Label statusLabel;

	private final MainViewModel viewModel;
	private ResourceBundle resources;
	/** One dialog for all errors, so several errors in a row do not open several windows. */
	private Alert errorAlert;

	public MainController(MainViewModel viewModel) {
		this.viewModel = viewModel;
	}

	/** Called by FXMLLoader after all @FXML fields are filled. */
	@Override
	public void initialize(URL location, ResourceBundle resources) {
		this.resources = resources;

		setupFilters();
		setupLists();
		setupDetails();
		setupStatus();
	}

	// 1. Search field and filters

	private void setupFilters() {
		// Bidirectional: typing changes the ViewModel, and the saved values of the ViewModel appear in the fields
		searchField.textProperty().bindBidirectional(viewModel.searchTextProperty());
		countryField.textProperty().bindBidirectional(viewModel.countryCodeProperty());
		populationField.textProperty().bindBidirectional(viewModel.minPopulationProperty());
		countSpinner.getValueFactory().valueProperty().bindBidirectional(viewModel.maxResultsProperty());

		bindValidation(countryField, countryError, viewModel.countryCodeErrorProperty());
		bindValidation(populationField, populationError, viewModel.minPopulationErrorProperty());

		loadingIndicator.visibleProperty().bind(viewModel.loadingProperty());
		exportBtn.disableProperty().bind(Bindings.isEmpty(viewModel.getResults()));

		// The offline notice is shown only when it has a text; managed = false -> a hidden notice takes no space
		offlineBanner.textProperty().bind(viewModel.bannerTextProperty());
		offlineBanner.visibleProperty().bind(viewModel.bannerTextProperty().isNotEmpty());
		offlineBanner.managedProperty().bind(offlineBanner.visibleProperty());
	}

	/** Shows the validation message under the field and turns the field red while it is invalid. */
	private void bindValidation(TextField field, Label errorLabel, StringProperty error) {
		errorLabel.textProperty().bind(error);
		errorLabel.visibleProperty().bind(error.isNotEmpty());
		error.addListener((obs, oldText, newText) -> field.pseudoClassStateChanged(INVALID, !newText.isEmpty()));
		field.pseudoClassStateChanged(INVALID, !error.get().isEmpty());
	}

	// 2. Lists (master)

	private void setupLists() {
		resultList.setItems(viewModel.getResults());
		bookmarkList.setItems(viewModel.getBookmarks());
		resultList.setCellFactory(list -> new CityCell());
		bookmarkList.setCellFactory(list -> new CityCell());

		resultList.getSelectionModel().selectedItemProperty().addListener((obs, oldCity, city) -> {
			if (city != null) {
				viewModel.selectCity(city);
			}
		});
		bookmarkList.getSelectionModel().selectedItemProperty().addListener((obs, oldCity, city) -> {
			if (city != null) {
				viewModel.selectCity(city);
			}
		});
	}

	/** How one city looks in the lists, for example "Debrecen, Hajdú-Bihar, Hungary". */
	private class CityCell extends ListCell<City> {
		@Override
		protected void updateItem(City city, boolean empty) {
			super.updateItem(city, empty);
			if (empty || city == null) {
				setText(null);
			} else {
				setText(String.format(resources.getString("city.list.item"), city.name(), city.region(), city.country()));
			}
		}
	}

	// 3. Details (detail)

	private void setupDetails() {
		// The details are visible only while a city is selected; otherwise the placeholder text is shown
		detailsPane.visibleProperty().bind(viewModel.selectedCityProperty().isNotNull());
		detailsPlaceholder.visibleProperty().bind(detailsPane.visibleProperty().not());
		viewModel.selectedCityProperty().addListener((obs, oldCity, city) -> showCity(city));

		weatherLabel.textProperty().bind(viewModel.weatherTextProperty());
		bookmarkBtn.textProperty().bind(Bindings.when(viewModel.selectedIsBookmarkedProperty())
				.then(resources.getString("city.btn.bookmark.remove"))
				.otherwise(resources.getString("city.btn.bookmark.add")));
	}

	/** Fills the detail labels with the selected city. */
	private void showCity(City city) {
		if (city == null) {
			return;
		}
		nameLabel.setText(city.name());
		countryLabel.setText(String.format(resources.getString("city.format.country"), city.country(), city.countryCode()));
		regionLabel.setText(city.region());
		populationLabel.setText(city.population() > 0
				? String.format(resources.getString("city.format.population"), city.population())
				: resources.getString("city.details.unknown"));
		coordinatesLabel.setText(String.format(resources.getString("city.format.coordinates"), city.latitude(), city.longitude()));
		elevationLabel.setText(String.format(resources.getString("city.format.elevation"), city.elevation()));
		timezoneLabel.setText(city.timezone());

		// true = load the picture in the background, so the window never waits for it
		String url = city.flagUrl();
		flagView.setImage(url.isEmpty() ? null : new Image(url, true));
	}

	@FXML
	private void handleToggleBookmark() {
		viewModel.toggleBookmark();
	}

	@FXML
	private void handleExport() {
		FileChooser chooser = new FileChooser();
		chooser.setTitle(resources.getString("city.dialog.export.title"));
		chooser.setInitialFileName(resources.getString("city.export.fileName"));
		chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(resources.getString("city.export.filter"), "*.csv"));
		File file = chooser.showSaveDialog(exportBtn.getScene().getWindow());
		if (file != null) { // null = the user pressed Cancel
			viewModel.exportResults(file.toPath());
		}
	}

	// 4. Status bar and error dialog

	private void setupStatus() {
		statusLabel.textProperty().bind(viewModel.statusTextProperty());
		viewModel.statusIsErrorProperty().addListener((obs, oldValue, isError) ->
				statusLabel.pseudoClassStateChanged(ERROR, isError));

		viewModel.alertMessageProperty().addListener((obs, oldText, text) -> {
			if (!text.isEmpty()) {
				showError(text);
			}
		});
	}

	/** Shows a WARNING dialog owned by the main window. show() does not block, the window keeps working. */
	private void showError(String message) {
		if (errorAlert == null) {
			errorAlert = new Alert(Alert.AlertType.WARNING);
			errorAlert.initOwner(statusLabel.getScene().getWindow());
			errorAlert.setTitle(resources.getString("city.dialog.error.title"));
			errorAlert.setHeaderText(resources.getString("city.dialog.error.header"));
		}
		errorAlert.setContentText(message);
		if (!errorAlert.isShowing()) {
			errorAlert.show();
		}
	}
}
