package cityexplorer.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;

/**
 * Talks to the Open-Meteo web API (free, no key) and turns its JSON answers into Java objects.
 * Every request runs in the background: the methods return a CompletableFuture immediately.
 */
public class CityApi {

	private static final String SEARCH_URL = "https://geocoding-api.open-meteo.com/v1/search";
	private static final String WEATHER_URL = "https://api.open-meteo.com/v1/forecast";
	private static final Duration TIMEOUT = Duration.ofSeconds(10);

	/** One client for the whole application (it is thread-safe and reusable). */
	private final HttpClient client = HttpClient.newBuilder()
			.connectTimeout(TIMEOUT)
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	/** Searches cities whose name starts with the given text. countryCode may be empty (= all countries). */
	public CompletableFuture<List<City>> searchCities(String name, int count, String countryCode) {
		String url = SEARCH_URL
				+ "?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8)
				+ "&count=" + count
				+ "&language=en&format=json";
		if (!countryCode.isEmpty()) {
			url += "&countryCode=" + countryCode;
		}
		return send(url, CityApi::parseCities);
	}

	/** Gets the current weather at the location of the city. */
	public CompletableFuture<Weather> currentWeather(City city) {
		String url = WEATHER_URL
				+ "?latitude=" + city.latitude()
				+ "&longitude=" + city.longitude()
				+ "&current=temperature_2m,wind_speed_10m,weather_code";
		return send(url, CityApi::parseWeather);
	}

	/**
	 * Sends a GET request in the background and converts the answer with the given parser.
	 * When the caller cancels the returned future, the HTTP request itself is stopped too.
	 */
	private <T> CompletableFuture<T> send(String url, Function<String, T> parser) {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(url))
				.timeout(TIMEOUT)
				.header("Accept", "application/json")
				.GET()
				.build();

		CompletableFuture<HttpResponse<String>> http = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());

		// When the answer arrives: check the status code, then parse the body
		CompletableFuture<T> result = http.thenApply(response -> parser.apply(checkStatus(response)));

		result.whenComplete((value, error) -> {
			if (result.isCancelled()) {
				http.cancel(true); // stop the network request as well
			}
		});
		return result;
	}

	/** Turns bad HTTP status codes into friendly errors. */
	private static String checkStatus(HttpResponse<String> response) {
		int status = response.statusCode();
		if (status == 429) {
			throw new ApiException("city.error.rateLimit"); // 429 = too many requests
		}
		if (status != 200) {
			throw new ApiException("city.error.server");
		}
		return response.body();
	}

	/** Converts the search answer {"results": [{...}, {...}]} into a list of cities. */
	static List<City> parseCities(String json) {
		List<City> cities = new ArrayList<>();
		// "results" is missing when nothing matches
		JSONArray results = new JSONObject(json).optJSONArray("results");
		if (results != null) {
			for (int i = 0; i < results.length(); i++) {
				cities.add(City.fromJson(results.getJSONObject(i)));
			}
		}
		return cities;
	}

	/** Converts the weather answer {"current": {"temperature_2m": 1.8, ...}} */
	static Weather parseWeather(String json) {
		JSONObject current = new JSONObject(json).getJSONObject("current");
		return new Weather(
				current.getDouble("temperature_2m"),
				current.getDouble("wind_speed_10m"),
				current.getInt("weather_code"));
	}

	/**
	 * Offline fallback: searches the sample cities that come with the application (cities.json),
	 * so the application still works without internet.
	 */
	public List<City> sampleCities(String name, String countryCode) {
		List<City> matches = new ArrayList<>();
		try (InputStream in = CityApi.class.getResourceAsStream("/cityexplorer/cities.json")) {
			if (in == null) {
				return matches;
			}
			String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			for (City city : parseCities(json)) {
				boolean nameMatches = city.name().toLowerCase().contains(name.toLowerCase());
				boolean countryMatches = countryCode.isEmpty() || city.countryCode().equalsIgnoreCase(countryCode);
				if (nameMatches && countryMatches) {
					matches.add(city);
				}
			}
		} catch (IOException e) {
			// the sample file is part of the application, so this should not happen: return nothing
		}
		return matches;
	}

	/** Translates any error of a request into a key of the resource bundle. */
	public static String errorKey(Throwable error) {
		// CompletableFuture wraps the real error in a CompletionException
		Throwable cause = (error instanceof CompletionException && error.getCause() != null)
				? error.getCause() : error;

		if (cause instanceof ApiException apiError) {
			return apiError.getMessageKey();
		}
		if (cause instanceof HttpTimeoutException) {
			return "city.error.timeout";
		}
		if (cause instanceof IOException) {
			return "city.error.offline"; // no connection, unknown host, ...
		}
		return "city.error.unknown";
	}

	/** True when the error means "the server cannot be reached" (then the sample data is used). */
	public static boolean isConnectionProblem(String errorKey) {
		return errorKey.equals("city.error.offline") || errorKey.equals("city.error.timeout");
	}

	/** Frees the threads and connections of the client when the application closes. */
	public void close() {
		client.shutdownNow();
	}
}
