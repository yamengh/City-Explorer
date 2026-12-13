package cityexplorer.model;

/**
 * An error from the web API. Instead of a raw message it carries a key of the resource bundle
 * (for example "city.error.rateLimit"), so the user sees a friendly text.
 */
public class ApiException extends RuntimeException {

	private final String messageKey;

	public ApiException(String messageKey) {
		super(messageKey);
		this.messageKey = messageKey;
	}

	public String getMessageKey() {
		return messageKey;
	}
}
