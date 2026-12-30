/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram
 */
package app.hushgram.extension.instagram.ads;

import app.hushgram.extension.shared.Utils;
import app.hushgram.extension.shared.diagnostics.HookStatus;

/**
 * Helper for the "Unlock Instagram Plus" patch.
 *
 * <p>Instagram asks one benefit checker, by name, whether this account has each Plus benefit it
 * checks on the phone. The patch asks {@link #benefit(String)} first: while the switch is on the
 * answer is yes for every benefit name, so the parts of Plus the phone decides for itself turn
 * on. Benefits Meta's server decides are not touched and stay whatever the account has. The
 * patch also asks {@link #hideSubscriptionUpsell()} before Meta's subscription entry point
 * opens, so the offer to subscribe isn't shown while the switch is on.
 */
public final class UnlockPlus {
    private static final String HOOK = "Instagram Plus benefit check";
    private static final String UPSELL_HOOK = "Meta subscription entry point";

    private UnlockPlus() {
    }

    /**
     * Whether [benefit] counts as this account's: true while the switch is on, whatever the
     * name. False sends the check on to Instagram's own answer. Never throws.
     */
    public static boolean benefit(String benefit) {
        try {
            HookStatus.invoked(UnlockPlusFeature.PATCH_NAME);
            return on();
        } catch (Throwable failure) {
            HookStatus.threw(UnlockPlusFeature.PATCH_NAME, HOOK, failure);
            return false;
        }
    }

    /** Whether Meta's subscription entry point stays shut: true while the switch is on. Never throws. */
    public static boolean hideSubscriptionUpsell() {
        try {
            HookStatus.invoked(UnlockPlusFeature.PATCH_NAME);
            return on();
        } catch (Throwable failure) {
            HookStatus.threw(UnlockPlusFeature.PATCH_NAME, UPSELL_HOOK, failure);
            return false;
        }
    }

    private static boolean on() {
        return Utils.settingsReady() && UnlockPlusFeature.UNLOCK.get();
    }
}
