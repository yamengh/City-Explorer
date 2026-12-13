package cityexplorer.model;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Everything the application writes to disk: the bookmarks file and the CSV export. */
public class FileStore {

	/** For example C:\Users\yamen\.cityexplorer\bookmarks.json */
	private final Path bookmarksFile = Path.of(System.getProperty("user.home"), ".cityexplorer", "bookmarks.json");

	/** Loads the saved bookmarks. A missing or broken file simply means "no bookmarks". */
	public List<City> loadBookmarks() {
		List<City> cities = new ArrayList<>();
		if (!Files.exists(bookmarksFile)) {
			return cities;
		}
		try {
			JSONArray array = new JSONArray(Files.readString(bookmarksFile));
			for (int i = 0; i < array.length(); i++) {
				cities.add(City.fromJson(array.getJSONObject(i)));
			}
		} catch (IOException | JSONException e) {
			cities.clear(); // unreadable file: start with an empty list
		}
		return cities;
	}

	/** Saves the bookmarks as a JSON array. */
	public void saveBookmarks(List<City> cities) throws IOException {
		JSONArray array = new JSONArray();
		for (City city : cities) {
			array.put(city.toJson());
		}
		Files.createDirectories(bookmarksFile.getParent());
		Files.writeString(bookmarksFile, array.toString(2)); // 2 = indentation, easier to read
	}

	/** Writes the cities to a CSV file with Apache Commons CSV (it handles commas and quotes in the text). */
	public static void exportCsv(List<City> cities, Path target) throws IOException {
		CSVFormat format = CSVFormat.DEFAULT.builder()
				.setHeader("name", "country", "region", "population", "latitude", "longitude", "elevation", "timezone")
				.get();
		try (Writer writer = Files.newBufferedWriter(target)) {
			writer.write('\uFEFF'); // byte order mark first: Excel then shows accented letters (é, ő) correctly
			try (CSVPrinter printer = new CSVPrinter(writer, format)) { // the header row is written here
				for (City city : cities) {
					printer.printRecord(city.name(), city.country(), city.region(), city.population(),
							city.latitude(), city.longitude(), city.elevation(), city.timezone());
				}
			}
		}
	}
}
