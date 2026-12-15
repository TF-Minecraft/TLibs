package net.tfminecraft.tlibs.feedback;

import java.util.Map;

/**
 * A protected look, declared by the plugin that owns it in its {@code message-themes.yml}. Themed text gets
 * nothing from its message type but the channel, sound and timings.
 *
 * @param look how the text looks
 * @param tags extra tags for its text, replacing palette tags of the same name
 */
public record Theme(String id, Look look, Map<String, Look> tags) {

	/** This theme in another colour, for a look that changes while the server runs. */
	public Theme withColour(String colour) {
		return new Theme(id, look.withColour(colour), tags);
	}
}
