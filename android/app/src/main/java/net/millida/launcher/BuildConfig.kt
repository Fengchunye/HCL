package net.millida.launcher

/** The upstream app-level helpers only ask for the launcher version and build switches. */
internal object BuildConfig {
    const val TEST_HOOKS: Boolean = false
    val VERSION_NAME: String get() = top.haicube.hcl.BuildConfig.VERSION_NAME
}
