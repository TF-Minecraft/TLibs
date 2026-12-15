package net.tfminecraft.tlibs.feedback;

import java.util.Locale;

/** What a message is for. Its look, sound and place on screen come from {@code message-style.yml}. */
public enum MessageType {
	/** Something worked. */
	SUCCESS,
	/** It failed, and there is a reason or next step to read. */
	ERROR,
	/** Refused, nothing lost, obvious fix: locked, too far, cooldown, no mana. */
	DENIED,
	/** Something may go wrong. */
	WARNING,
	/** Act now. */
	DANGER,
	/** Neutral facts. */
	INFO,
	/** Optional advice. */
	TIP,
	/** The player gained something. */
	REWARD,
	/** Working, waiting or counting down. */
	PROGRESS,
	/** Type an answer in chat. */
	PROMPT,
	/** Click to accept or refuse. */
	CONFIRM,
	/** Command help. */
	USAGE,
	/** Headers and help pages. */
	LIST,
	/** News for everyone: war, battles. */
	BROADCAST,
	/** Staff only. */
	STAFF;

	/** The name used in the config files. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** The type with this config name, or null. */
	public static MessageType byId(String id) {
		for (MessageType type : values()) {
			if (type.id().equalsIgnoreCase(id)) {
				return type;
			}
		}
		return null;
	}
}
