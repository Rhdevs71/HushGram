/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 * Ported from https://github.com/Rhdevs71/dududu (v1.29.0).
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.patches.all.misc.installer

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.morphe.patches.all.misc.fix.changepackageinstaller.changePackageInstallerPatch

@Suppress("unused")
val changeInstallerSource = patch(
        name = "Change installer source",
        description = "Spoofs the installer source so the app appears to be installed from an app store.",
        default = false,
) {
        category("Updates")
        val packageInstallerName =
            stringOption(
                key = "packageInstallerName",
                default = "com.android.vending",
                values =
                    mapOf(
                        "Google Play" to "com.android.vending",
                        "Samsung Galaxy Store" to "com.sec.android.app.samsungapps",
                        "Amazon Appstore" to "com.amazon.venezia",
                        "Huawei AppGallery" to "com.huawei.appmarket",
                        "Xiaomi GetApps" to "com.xiaomi.mipicks",
                    ),
                title = "Spoofed package installer name",
            )

        dependsOn(
            changePackageInstallerPatch { packageInstallerName.value!! },
        )
    }
