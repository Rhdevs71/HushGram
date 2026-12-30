/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram
 */
package app.hushgram.extension.instagram.ads;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import app.hushgram.extension.shared.SettingsContextRule;
import app.hushgram.extension.shared.diagnostics.HookStatus;
import app.hushgram.extension.shared.settings.BaseSettings;
import app.hushgram.extension.shared.settings.HushgramPause;
import app.hushgram.extension.shared.settings.PauseForTests;

/** What Instagram's Plus benefit check hands back while Unlock Instagram Plus is on. */
@RunWith(RobolectricTestRunner.class)
public class UnlockPlusTest {
    @Rule public final SettingsContextRule settings = new SettingsContextRule();

    @Before
    public void enable() {
        BaseSettings.PAUSED.save(false);
        PauseForTests.resume();
        UnlockPlusFeature.UNLOCK.save(true);
        HookStatus.clear();
    }

    @After
    public void restore() {
        UnlockPlusFeature.UNLOCK.resetToDefault();
        BaseSettings.PAUSED.save(false);
        PauseForTests.resume();
        HookStatus.clear();
    }

    /** It starts on, and needs no restart: each benefit is asked again the next time it's checked. */
    @Test
    public void theSwitchStartsOnAndNeedsNoRestart() {
        UnlockPlusFeature.UNLOCK.resetToDefault();
        assertTrue(UnlockPlusFeature.UNLOCK.get());
        assertFalse(UnlockPlusFeature.UNLOCK.rebootApp);
    }

    /** On, every benefit name counts as this account's, and the hook counts as reached. */
    @Test
    public void onEveryBenefitIsThisAccounts() {
        assertTrue(UnlockPlus.benefit("custom_app_icon"));
        assertTrue(UnlockPlus.benefit("anything_else"));
        assertTrue(UnlockPlus.benefit(null));
        assertTrue(HookStatus.missing(UnlockPlusFeature.PATCH_NAME).toString(),
                HookStatus.missing(UnlockPlusFeature.PATCH_NAME).isEmpty());
    }

    /** Off, paused or before the settings are read, Instagram's own check decides. */
    @Test
    public void offPausedAndUnreadyLeaveTheCheckToInstagram() {
        UnlockPlusFeature.UNLOCK.save(false);
        assertFalse("off", UnlockPlus.benefit("custom_app_icon"));
        UnlockPlusFeature.UNLOCK.save(true);

        BaseSettings.PAUSED.save(true);
        PauseForTests.pause(HushgramPause.Reason.SWITCH);
        assertFalse("paused", UnlockPlus.benefit("custom_app_icon"));
        BaseSettings.PAUSED.save(false);
        PauseForTests.resume();

        SettingsContextRule.withoutContext(() -> assertFalse("no context", UnlockPlus.benefit("custom_app_icon")));
        SettingsContextRule.beforeThePauseIsDecided(
                () -> assertFalse("pause undecided", UnlockPlus.benefit("custom_app_icon")));

        assertTrue("back on", UnlockPlus.benefit("custom_app_icon"));
    }

    /** Meta's subscription offer stays shut only while the switch is on. */
    @Test
    public void theSubscriptionOfferStaysShutOnlyWhileTheSwitchIsOn() {
        assertTrue("on", UnlockPlus.hideSubscriptionUpsell());

        UnlockPlusFeature.UNLOCK.save(false);
        assertFalse("off", UnlockPlus.hideSubscriptionUpsell());
        UnlockPlusFeature.UNLOCK.save(true);

        BaseSettings.PAUSED.save(true);
        PauseForTests.pause(HushgramPause.Reason.SWITCH);
        assertFalse("paused", UnlockPlus.hideSubscriptionUpsell());
        BaseSettings.PAUSED.save(false);
        PauseForTests.resume();

        SettingsContextRule.withoutContext(() -> assertFalse("no context", UnlockPlus.hideSubscriptionUpsell()));

        assertTrue("back on", UnlockPlus.hideSubscriptionUpsell());
    }
}
