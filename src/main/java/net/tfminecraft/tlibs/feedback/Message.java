package net.tfminecraft.tlibs.feedback;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.command.CommandSender;

import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * One message with its placeholders filled in: send it, or take its text for a menu, dialog, kick screen or
 * sidebar. The methods that change something return a new message.
 */
public final class Message {
	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
			.hexColors().useUnusualXRepeatedCharacterHexFormat().build();

	static volatile MessageDelivery delivery = new ServerDelivery((task, ticks) -> { }, System::currentTimeMillis);

	private final String id;
	private final MessageType type;
	private final Entry entry;
	private final Theme theme;
	private final List<Arg> args;
	private final MessageStyle style;
	private final Set<Channel> channels;
	private final boolean lightBackground;
	private final float progress;

	private Message(String id, MessageType type, Entry entry, Theme theme, List<Arg> args, MessageStyle style,
			Set<Channel> channels, boolean lightBackground, float progress) {
		this.id = id;
		this.type = type;
		this.entry = entry;
		this.theme = theme;
		this.args = args;
		this.style = style;
		this.channels = channels;
		this.lightBackground = lightBackground;
		this.progress = progress;
	}

	static Message of(String id, MessageType type, Entry entry, Theme theme, List<Arg> args) {
		MessageStyle style = MessageStyle.current();
		Set<Channel> channels = entry.channels();
		return new Message(id, type, entry, theme, args, style,
				channels == null ? style.type(type).channels() : channels, false, 1f);
	}

	/** The same message somewhere else on the screen. */
	public Message on(Channel first, Channel... more) {
		return new Message(id, type, entry, theme, args, style, Collections.unmodifiableSet(EnumSet.of(first, more)),
				lightBackground, progress);
	}

	/** The same message in a theme, such as one whose colour was just worked out with {@link Theme#withColour}. */
	public Message withTheme(Theme other) {
		return new Message(id, type, entry, other, args, style, channels, lightBackground, progress);
	}

	/** The same message in the dark palette, for menu titles and book pages. */
	public Message onLightBackground() {
		return new Message(id, type, entry, theme, args, style, channels, true, progress);
	}

	/** The same message with its boss bar filled this far, from 0 to 1. Only matters on {@link Channel#BOSS_BAR}. */
	public Message withProgress(double filled) {
		return new Message(id, type, entry, theme, args, style, channels, lightBackground,
				(float) Math.max(0, Math.min(1, filled)));
	}

	/** Shows the message to a player. The console and other senders get it as chat. */
	public void send(CommandSender to) {
		delivery.deliver(to, this);
	}

	/** Shows the message to several players. */
	public void sendAll(Iterable<? extends CommandSender> everyone) {
		everyone.forEach(this::send);
	}

	public MessageType type() {
		return type;
	}

	/** The theme, or null when the type decides the look. */
	public Theme theme() {
		return theme;
	}

	public Set<Channel> channels() {
		return channels;
	}

	/** Whether there is nothing to show: the text was set to "" in the config. */
	public boolean isEmpty() {
		return text().isEmpty();
	}

	/** The text with its look, without the chat prefix. */
	public Component component() {
		return render(text());
	}

	/** {@link #component()} for an item name, which Minecraft would otherwise make italic. */
	public Component item() {
		return notItalic(component());
	}

	/** Each line as {@link #item()}, for item lore. */
	public List<Component> itemLines() {
		List<Component> lines = new ArrayList<>();
		for (String line : text().split("\n", -1)) {
			lines.add(notItalic(render(line)));
		}
		return lines;
	}

	/** {@link #component()} as a string with section codes. Clicks, hovers and fonts are lost. */
	public String legacy() {
		return LEGACY.serialize(component());
	}

	/** The visible characters only. */
	public String plain() {
		return PlainTextComponentSerializer.plainText().serialize(component());
	}

	/** The text as it looks in chat, with its prefix. */
	Component chat() {
		String prefix = entry.prefix() != null ? entry.prefix() : theme != null ? "" : style().prefix();
		return prefix.isEmpty() ? component() : Component.textOfChildren(render(prefix), component());
	}

	Component subtitle() {
		return entry.subtitle() == null ? Component.empty() : render(entry.subtitle());
	}

	/** The sound to play, or null for none. */
	Sound sound() {
		SoundSpec own = entry.soundSpec();
		return (own != null ? own : style().soundSpec()).sound();
	}

	String id() {
		return id;
	}

	float progress() {
		return progress;
	}

	TypeStyle style() {
		return style.type(type);
	}

	private String text() {
		return entry.text() == null ? "" : entry.text();
	}

	private Component render(String text) {
		Look look = theme != null ? theme.look() : style().look();
		return style.format(look, theme != null ? theme.tags() : Map.of(), lightBackground, args).render(text);
	}

	private static Component notItalic(Component text) {
		return text.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
	}
}
