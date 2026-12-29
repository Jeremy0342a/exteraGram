// AetherGram. GPL v3 or later.
package com.aethergram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;

/** Ghost Mode: filters outgoing requests in one place (ConnectionsManager). */
public final class AetherGhost {
    public static final String HIDE_READ = "ghost_read";
    public static final String HIDE_TYPING = "ghost_typing";
    public static final String HIDE_ONLINE = "ghost_online";

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("aethergram", Context.MODE_PRIVATE);
    }

    public static boolean get(String key) {
        return prefs().getBoolean(key, false);
    }

    public static void set(String key, boolean value) {
        prefs().edit().putBoolean(key, value).apply();
    }

    /** Returns true if the request must not be sent. May rewrite the request. */
    public static boolean shouldBlock(TLObject request) {
        if (request instanceof TL_account.updateStatus) {
            if (get(HIDE_ONLINE)) {
                ((TL_account.updateStatus) request).offline = true;
            }
            return false;
        }
        if (request instanceof TLRPC.TL_messages_setTyping
                || request instanceof TLRPC.TL_messages_setEncryptedTyping) {
            return get(HIDE_TYPING);
        }
        if (request instanceof TLRPC.TL_messages_readHistory
                || request instanceof TLRPC.TL_channels_readHistory
                || request instanceof TLRPC.TL_messages_readDiscussion
                || request instanceof TLRPC.TL_messages_readEncryptedHistory
                || request instanceof TLRPC.TL_messages_readMessageContents
                || request instanceof TLRPC.TL_channels_readMessageContents) {
            return get(HIDE_READ);
        }
        return false;
    }
}
