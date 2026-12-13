# City Explorer

A JavaFX desktop client for the free [Open-Meteo](https://open-meteo.com/) web API.
Type a city name: matching cities appear in a list while you type. Select one to see its
country flag, region, population, coordinates, elevation, time zone and the current weather.
Cities can be bookmarked (saved locally) and the results can be exported to CSV.

Course project for GUI Programming, topic 2: REST API Client.

## Technical requirements

- OpenJDK 27
- JavaFX 27 (downloaded by Maven)
- Maven 3.9+
- Internet connection for live data (optional, see *Offline mode*)

Libraries: `javafx-controls`, `javafx-fxml`, `org.json`, `commons-csv`.
JDK modules: `java.net.http`, `java.prefs`.

## Build and run

```
mvn clean javafx:run
```

In IntelliJ IDEA: open the folder as a Maven project and run **Maven → Plugins → javafx → javafx:run**
(or start `cityexplorer.CityExplorerApp` directly in an IntelliJ version that supports Java 27).

## Web APIs used (public, free, no API key needed)

| Purpose | URL |
|---|---|
| City search | `https://geocoding-api.open-meteo.com/v1/search?name=...&count=...&countryCode=...` |
| Current weather | `https://api.open-meteo.com/v1/forecast?latitude=...&longitude=...&current=...` |
| Flag images | `https://flagcdn.com/w160/<country code>.png` |

### Offline mode

If the server cannot be reached (no internet or timeout), the application searches the 20 sample
cities in `resources/cityexplorer/cities.json` (real data saved from the API) and shows a yellow
notice. So the application can always be tested.

## Features

- Search while typing with a 400 ms debounce (`PauseTransition`)
- The previous request is cancelled when a new one starts; a request counter makes sure that a late
  answer never overwrites newer results
- All HTTP requests are asynchronous (`HttpClient.sendAsync`), with a loading indicator
- Master-detail view: city list (Results / Bookmarks tabs) and a details panel with flag and weather
- Filters with validation and red highlighting: country code (2 letters), minimum population
  (whole number ≥ 0), maximum number of results (1–50)
- Friendly messages for no internet, timeout, rate limit (HTTP 429) and server errors
- Bookmarks saved as JSON (also viewable offline); export of the results to CSV
- Settings remembered between sessions: window size, search text and filters

## Project structure (MVVM)

```
src/
  module-info.java
  cityexplorer/CityExplorerApp.java           entry point: creates the parts, window size
  cityexplorer/model/City.java                one city (record) + JSON conversion
  cityexplorer/model/Weather.java             current weather (record)
  cityexplorer/model/ApiException.java        API error with a message key
  cityexplorer/model/CityApi.java             HTTP requests, JSON parsing, offline sample data
  cityexplorer/model/FileStore.java           bookmarks file + CSV export
  cityexplorer/viewmodel/MainViewModel.java   state and logic (debounce, cancel, validation, settings)
  cityexplorer/view/MainController.java       binds the FXML controls to the ViewModel
resources/cityexplorer/
  cityexplorer.fxml, cityexplorer.css, cityexplorer.properties, cities.json
```

## Where data is stored

- Bookmarks: `<user home>/.cityexplorer/bookmarks.json`
- Settings: Java Preferences, node `cityexplorer` (on Windows in the registry under
  `HKEY_CURRENT_USER\Software\JavaSoft\Prefs\cityexplorer`)

## Known limitations

- The minimum population filter is applied to the results the API returns, so with a strict
  filter fewer than "Max. results" cities may be shown.
- Some places have no population data in the API; they show "unknown" and are hidden when a
  minimum population is set.
- Weather and flags need an internet connection; in offline mode only the city data is shown.
- Only English texts are provided (all texts are in `cityexplorer.properties`, ready for translation).
- IntelliJ IDEA versions older than Java 27 support cannot read the Java 27 JavaFX modules
  ("module not found: javafx.controls" on the IDE's own Run button); `javafx:run` works in every version.
