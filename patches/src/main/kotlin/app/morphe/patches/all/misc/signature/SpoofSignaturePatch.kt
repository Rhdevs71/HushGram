/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 * Ported from https://github.com/Rhdevs71/dududu (v1.29.0).
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.patches.all.misc.signature

import app.morphe.patcher.patch.patch
import app.morphe.patches.all.misc.fix.spoofsignature.spoofSignaturePatch

@Suppress("unused")
val spoofSignature = patch(
        name = "Spoof signature",
        description = "Spoofs the package signature of the original APK.",
        default = false,
) {
        category("Updates")
        dependsOn(spoofSignaturePatch)
    }
