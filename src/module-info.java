module org.nye.cityexplorer {
	// JavaFX Modules
	requires javafx.controls;
	requires javafx.fxml;

	// JDK Modules
	requires java.net.http;
	requires java.prefs;

	// Third-party Library Dependencies
	requires org.json;
	requires org.apache.commons.csv;

	// Package reflection access for JavaFX runtime
	opens cityexplorer to javafx.graphics;
	opens cityexplorer.view to javafx.fxml;

	// Package exports
	exports cityexplorer;
}
