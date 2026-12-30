/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram
 */
package app.morphe.patches.instagram.ads.plus

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.instagram.misc.extension.EXTENSION_PACKAGE
import app.morphe.patches.instagram.misc.extension.classesLoadingString
import app.morphe.patches.instagram.misc.extension.enableFeatureStatus
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch
import app.morphe.patches.instagram.misc.extension.loadsString
import app.morphe.patches.instagram.misc.extension.requireLocals
import app.morphe.patches.instagram.misc.settings.settingsPatch
import app.morphe.patches.shared.compat.AppCompatibilities
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method

internal const val UNLOCK_PATCH = "Unlock Instagram Plus"

/** Asked first by Instagram's Plus benefit check: yes means this account has the benefit. */
internal const val PLUS_BENEFIT = "$EXTENSION_PACKAGE/ads/UnlockPlus;->benefit(Ljava/lang/String;)Z"

/** What the benefit check logs for the answer it reads, held by its class. */
internal const val PLUS_BENEFIT_ACTIVE = "is_benefit_active"

/** Asked first where Meta's subscription entry point opens: yes means it stays shut. */
internal const val PLUS_UPSELL_HIDE = "$EXTENSION_PACKAGE/ads/UnlockPlus;->hideSubscriptionUpsell()Z"

/** The Bloks controller Meta's subscription entry point opens, loaded by the method that opens it. */
internal const val PLUS_UPSELL_ENTRY = "com.bloks.www.mv.unified_entry_point.controller"

/** The screen the subscription entry point opens from, its first parameter. */
internal const val FRAGMENT_ACTIVITY = "Landroidx/fragment/app/FragmentActivity;"

@Suppress("unused")
val unlockPlusPatch = patch(
    name = "Unlock Instagram Plus",
    description = "Turns on the Plus benefits Instagram checks on this phone, and keeps Meta's " +
        "subscription offer from opening. Benefits Meta's server decides stay as they are. " +
        "Starts on. Turn it off in HushGram settings > Ads and privacy.",
) {
    category("Ads")
    dependsOn(settingsPatch, instagramExtensionPatch)
    compatibleWith(*AppCompatibilities.instagram())

    execute {
        val checker = findPlusBenefitChecker()
        val upsell = findSubscriptionUpsell()
        unlockPlusBenefits(checker)
        holdSubscriptionUpsell(upsell)
        enableFeatureStatus("$EXTENSION_PACKAGE/ads/UnlockPlusFeature;")
    }
}

private fun refuseUnlock(detail: String): Nothing = throw PatchException("$UNLOCK_PATCH: $detail")

/**
 * Instagram's Plus benefit check: the one public instance method taking a benefit's name and
 * answering a boolean in the class that holds [PLUS_BENEFIT_ACTIVE]. Every Plus benefit the
 * phone decides for itself is asked here by name, so answering yes turns those on; what Meta's
 * server decides never reaches it. Fails before anything changes when it isn't found exactly
 * once.
 */
internal fun findPlusBenefitChecker(): Method {
    val checkers = classesLoadingString(PLUS_BENEFIT_ACTIVE).flatMap { it.methods }.filter { method ->
        AccessFlags.PUBLIC.isSet(method.accessFlags) && !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.implementation != null && method.returnType == "Z" &&
            method.parameterTypes.map(Any::toString) == listOf("Ljava/lang/String;")
    }
    return checkers.singleOrNull()
        ?: refuseUnlock("expected one Plus benefit checker beside \"$PLUS_BENEFIT_ACTIVE\", found ${checkers.size}")
}

/**
 * Asks [PLUS_BENEFIT] first in the checker, with the benefit's name: a yes is the answer, a no
 * falls through to Instagram's own check untouched. Nothing holds a local before the method's
 * first instruction, so v0 is free for the answer.
 */
internal fun unlockPlusBenefits(checker: Method) {
    val method = mutableClassDefBy(checker.definingClass).methods.single {
        it.name == checker.name && it.returnType == checker.returnType &&
            it.parameterTypes.map(Any::toString) == checker.parameterTypes.map(Any::toString)
    }
    method.requireLocals(UNLOCK_PATCH, 1)
    method.addInstructions(
        0,
        """
            invoke-static { p1 }, $PLUS_BENEFIT
            move-result v0
            if-eqz v0, :check
            return v0
        """,
        ExternalLabel("check", method.getInstruction(0)),
    )
}

/**
 * Where Meta's subscription entry point opens: the one method loading [PLUS_UPSELL_ENTRY] that
 * takes the screen, the session and a name, and answers nothing. Fails before anything changes
 * when it isn't found exactly once.
 */
internal fun findSubscriptionUpsell(): Method {
    val parameters = listOf(FRAGMENT_ACTIVITY, USER_SESSION, "Ljava/lang/String;")
    val entries = classesLoadingString(PLUS_UPSELL_ENTRY).flatMap { it.methods }.filter { method ->
        method.implementation != null && method.returnType == "V" &&
            method.parameterTypes.map(Any::toString) == parameters &&
            loadsString(method, PLUS_UPSELL_ENTRY)
    }
    return entries.singleOrNull()
        ?: refuseUnlock("expected one subscription entry point loading \"$PLUS_UPSELL_ENTRY\", found ${entries.size}")
}

/**
 * Makes the entry point hand back at its first instruction while the switch is on, before the
 * subscription offer opens. Off and Pause open it as Instagram does. Nothing holds a local
 * before the method's first instruction, so v0 is free.
 */
internal fun holdSubscriptionUpsell(upsell: Method) {
    val method = mutableClassDefBy(upsell.definingClass).methods.single {
        it.name == upsell.name && it.returnType == upsell.returnType &&
            it.parameterTypes.map(Any::toString) == upsell.parameterTypes.map(Any::toString)
    }
    method.requireLocals(UNLOCK_PATCH, 1)
    method.addInstructions(
        0,
        """
            invoke-static { }, $PLUS_UPSELL_HIDE
            move-result v0
            if-eqz v0, :open
            return-void
        """,
        ExternalLabel("open", method.getInstruction(0)),
    )
}
