package com.forcesleep.core

import com.forcesleep.BuildConfig
import java.security.MessageDigest

/** Public stand-in for the owner's private PIN rule: a fixed PIN, set with `forceSleepLitePin` at build time. */
object PinRule {
    fun matches(input: String): Boolean = BuildConfig.LITE_PIN.length >= 6 &&
        MessageDigest.isEqual(input.filter { it.isDigit() }.toByteArray(), BuildConfig.LITE_PIN.toByteArray())
}
