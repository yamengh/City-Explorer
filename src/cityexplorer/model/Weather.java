package cityexplorer.model;

/** The current weather at a city. code = WMO weather code (0 = clear sky, 61 = rain, ...). */
public record Weather(double temperature, double windSpeed, int code) {
}
