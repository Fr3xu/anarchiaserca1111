package pl.kiwihub.staty;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

public final class Msg {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    public static final String PREFIX = "&8[&aKiwi&2Hub&8] &7";

    private Msg() {
    }

    /** Zamienia tekst z kolorami &a, &l itd. na Component. */
    public static Component c(String s) {
        return LEGACY.deserialize(s);
    }

    /** Wiadomość z prefiksem. */
    public static void send(CommandSender to, String s) {
        to.sendMessage(c(PREFIX + s));
    }

    /** Wiadomość bez prefiksu. */
    public static void raw(CommandSender to, String s) {
        to.sendMessage(c(s));
    }
}
