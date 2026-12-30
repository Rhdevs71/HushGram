/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram
 */
package app.hushgram.extension.instagram.ads;

import static java.lang.Boolean.TRUE;

import java.util.Collections;
import java.util.List;

import app.hushgram.extension.instagram.settings.RegisteredFamily;
import app.hushgram.extension.shared.L10n;
import app.hushgram.extension.shared.settings.BooleanSetting;
import app.hushgram.extension.shared.settings.Setting;

/**
 * The "Unlock Instagram Plus" family, registered from its own folder. Its one switch answers
 * Instagram's Plus benefit check yes while it's on ({@link UnlockPlus}); it starts on, so Plus
 * is unlocked out of the box, and Meta can see the answers it changes, so it carries the red !.
 */
public final class UnlockPlusFeature extends RegisteredFamily {
    /** The name Morphe Manager lists the patch under, and its hooks report under in Hook status. */
    public static final String PATCH_NAME = "Unlock Instagram Plus";

    /** Plus benefits checked on the phone count as this account's. On to start. */
    public static final BooleanSetting UNLOCK = new BooleanSetting("hushgram_unlock_plus", TRUE);

    public UnlockPlusFeature() {
        super("UNLOCK_PLUS", "Unlock Instagram Plus", UNLOCK);
    }

    @Override
    protected boolean status() {
        return false;
    }

    @Override
    protected List<Setting<?>> metaSees() {
        return Collections.<Setting<?>>singletonList(UNLOCK);
    }

    @Override
    protected void rows(Rows rows) {
        rows.toggle(L10n.t("Ads and privacy"), UNLOCK, L10n.t("Unlock Instagram Plus"),
                L10n.t("Turns on the Plus benefits Instagram checks on this phone, and keeps Meta's "
                        + "subscription offer from opening. Benefits Meta's server decides stay as they are."));
    }
}
