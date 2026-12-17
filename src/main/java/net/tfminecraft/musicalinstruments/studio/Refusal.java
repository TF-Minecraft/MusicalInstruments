package net.tfminecraft.musicalinstruments.studio;

import org.bukkit.entity.Player;
import net.tfminecraft.musicalinstruments.util.Texts;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;

/** Something the studio refuses to do, with the text from messages.yml that tells the player why. */
public final class Refusal extends IllegalArgumentException {
    private final transient Message message;

    private Refusal(Message message, Throwable cause) {
        super(message.plain(), cause);
        this.message = message;
    }

    /** Refused with a reason or next step to read. */
    static Refusal error(String key, Object... values) {
        return new Refusal(Texts.get(MessageType.ERROR, key, values), null);
    }

    static Refusal error(Throwable cause, String key, Object... values) {
        return new Refusal(Texts.get(MessageType.ERROR, key, values), cause);
    }

    /** Refused with nothing lost and an obvious fix; shown above the hotbar. */
    static Refusal denied(String key, Object... values) {
        return new Refusal(Texts.get(MessageType.DENIED, key, values), null);
    }

    static Refusal usage(String usage) {
        return new Refusal(Texts.get(MessageType.USAGE, "music.usage", "usage", usage), null);
    }

    /**
     * Tells a player why something was refused.
     *
     * @param barTaken whether a menu or the recording display covers the space above the hotbar
     */
    static void tell(Player player, IllegalArgumentException reason, boolean barTaken) {
        if (reason instanceof Refusal refusal) {
            Texts.visible(refusal.message, barTaken).send(player);
        } else {
            Texts.error(player, "studio.refused", "reason", reason.getMessage());
        }
    }
}
