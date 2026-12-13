package cityexplorer.model;

import org.json.JSONObject;

/**
 * One place returned by the search. A record is a small immutable data class:
 * Java creates the constructor, the getters (name(), country(), ...), equals() and toString().
 */
public record City(long id, String name, String country, String countryCode, String region,
		long population, double latitude, double longitude, double elevation, String timezone) {

	/** Link to the flag picture of the country of the city (flagcdn.com, free, no key). */
	public String flagUrl() {
		if (countryCode.isEmpty()) {
			return "";
		}
		return "https://flagcdn.com/w160/" + countryCode.toLowerCase() + ".png";
	}

	/**
	 * Reads a city from JSON. The API, the bookmarks file and the offline sample file
	 * all use the same field names, so this one method works for all three.
	 * optX(...) returns a default value when a field is missing.
	 */
	public static City fromJson(JSONObject json) {
		return new City(
				json.getLong("id"),
				json.getString("name"),
				json.optString("country", "-"),
				json.optString("country_code", ""),
				json.optString("admin1", "-"),
				json.optLong("population", 0),
				json.getDouble("latitude"),
				json.getDouble("longitude"),
				json.optDouble("elevation", 0),
				json.optString("timezone", "-"));
	}

	/** Writes the city as JSON (used for the bookmarks file). */
	public JSONObject toJson() {
		JSONObject json = new JSONObject();
		json.put("id", id);
		json.put("name", name);
		json.put("country", country);
		json.put("country_code", countryCode);
		json.put("admin1", region);
		json.put("population", population);
		json.put("latitude", latitude);
		json.put("longitude", longitude);
		json.put("elevation", elevation);
		json.put("timezone", timezone);
		return json;
	}
}
