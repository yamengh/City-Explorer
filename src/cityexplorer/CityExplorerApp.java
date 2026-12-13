package cityexplorer;

import cityexplorer.view.MainController;
import cityexplorer.viewmodel.MainViewModel;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.util.ResourceBundle;
import java.util.prefs.Preferences;

/**
 * City Explorer: a desktop client for the free Open-Meteo web API.
 *
 * Structure (MVVM):
 * - model:     City, Weather, ApiException, CityApi (HTTP requests + JSON), FileStore (bookmarks + CSV)
 * - viewmodel: MainViewModel (state of the window, search logic, validation, saved settings)
 * - view:      cityexplorer.fxml + cityexplorer.css + MainController (only bindings)
 *
 * This class creates the parts, connects them and shows the window.
 */
public class CityExplorerApp extends Application {

	private final Preferences prefs = Preferences.userRoot().node("cityexplorer");
	private Stage stage;
	private MainViewModel viewModel;

	@Override
	public void start(Stage primaryStage) throws Exception {
		stage = primaryStage;
		ResourceBundle bundle = ResourceBundle.getBundle("cityexplorer.cityexplorer");

		// An unexpected error: show a friendly dialog instead of crashing or printing a stack trace
		Thread.setDefaultUncaughtExceptionHandler((thread, error) -> Platform.runLater(() -> {
			Alert alert = new Alert(Alert.AlertType.ERROR, bundle.getString("city.dialog.unexpected.content"));
			alert.setHeaderText(bundle.getString("city.dialog.unexpected.header"));
			alert.show();
		}));

		// MVVM: the ViewModel is created first, then given to the controller of the view
		viewModel = new MainViewModel(bundle);
		FXMLLoader loader = new FXMLLoader(getClass().getResource("/cityexplorer/cityexplorer.fxml"), bundle);
		loader.setController(new MainController(viewModel));
		Parent root = loader.load();

		// Window size of the last session (1000 x 650 the first time)
		Scene scene = new Scene(root, prefs.getDouble("width", 1000), prefs.getDouble("height", 650));
		scene.getStylesheets().add(getClass().getResource("/cityexplorer/cityexplorer.css").toExternalForm());

		primaryStage.setTitle(bundle.getString("city.title"));
		primaryStage.setScene(scene);
		primaryStage.setMinWidth(760);
		primaryStage.setMinHeight(480);
		primaryStage.setMaximized(prefs.getBoolean("maximized", false));
		primaryStage.show();
	}

	/** Called by JavaFX when the window is closed: save the window size and stop everything cleanly. */
	@Override
	public void stop() {
		if (viewModel == null) {
			return; // start() did not finish, nothing to save
		}
		prefs.putBoolean("maximized", stage.isMaximized());
		if (!stage.isMaximized()) {
			prefs.putDouble("width", stage.getScene().getWidth());
			prefs.putDouble("height", stage.getScene().getHeight());
		}
		viewModel.shutdown();
	}

	public static void main(String[] args) {
		launch(args);
	}
}
