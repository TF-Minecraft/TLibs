package net.tfminecraft.tlibs.feedback;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * For unit tests: catches messages instead of showing them, so a test compares the type and the visible text and
 * keeps passing when colours change. Needs no server.
 *
 * <pre>{@code
 * try (SentMessages sent = SentMessages.record()) {
 *     locks.open(player);
 *     sent.assertSent(player, MessageType.DENIED, "Locked | You need a key");
 * }
 * }</pre>
 */
public final class SentMessages implements MessageDelivery, AutoCloseable {

	/** A caught message and who it was for. */
	public record Sent(CommandSender to, Message message) {
		@Override
		public String toString() {
			return message.type() + " \"" + message.plain() + '"';
		}
	}

	private final MessageDelivery before = Message.delivery;
	private final List<Sent> sent = new CopyOnWriteArrayList<>();

	private SentMessages() {
	}

	/** Starts catching every message until {@link #close()}. */
	public static SentMessages record() {
		SentMessages recorder = new SentMessages();
		Message.delivery = recorder;
		return recorder;
	}

	@Override
	public void deliver(CommandSender to, Message message) {
		if (!message.isEmpty()) {
			sent.add(new Sent(to, message));
		}
	}

	@Override
	public void hideBossBar(Player player, String id) {
		// Nothing is shown, so there is nothing to hide.
	}

	/** Everything caught so far, oldest first. */
	public List<Sent> all() {
		return new ArrayList<>(sent);
	}

	/** Fails unless this exact text was sent to someone with this type. */
	public void assertSent(CommandSender to, MessageType type, String plainText) {
		for (Sent one : sent) {
			if (one.to().equals(to) && one.message().type() == type && one.message().plain().equals(plainText)) {
				return;
			}
		}
		throw new AssertionError("Expected " + type + " \"" + plainText + "\" but got " + describe());
	}

	/** Fails if anything was sent. */
	public void assertNothingSent() {
		if (!sent.isEmpty()) {
			throw new AssertionError("Expected no messages but got " + describe());
		}
	}

	private String describe() {
		return sent.stream().map(Sent::toString).collect(Collectors.joining(", ", "[", "]"));
	}

	/** Forgets what was caught so far. */
	public void clear() {
		sent.clear();
	}

	/** Stops catching messages. */
	@Override
	public void close() {
		Message.delivery = before;
	}
}
