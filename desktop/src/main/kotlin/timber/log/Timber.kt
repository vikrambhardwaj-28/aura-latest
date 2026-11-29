package timber.log

/**
 * Lightweight JVM logging shim compatible with Android Timber calls inside shared
 * :innertube, :lrclib, and :kugou modules when running in the macOS desktop app.
 */
object Timber {
    fun d(message: String, vararg args: Any?) = Unit

    fun d(t: Throwable?, message: String, vararg args: Any?) = Unit

    fun i(message: String, vararg args: Any?) = Unit

    fun w(message: String, vararg args: Any?) = Unit

    fun w(t: Throwable?, message: String, vararg args: Any?) = Unit

    fun e(message: String, vararg args: Any?) {
        System.err.println("[Aura ERROR] $message")
    }

    fun e(t: Throwable?, message: String? = null, vararg args: Any?) {
        if (!message.isNullOrBlank()) {
            System.err.println("[Aura ERROR] $message")
        }
        t?.printStackTrace(System.err)
    }

    fun tag(tag: String): Tree = Tree(tag)

    class Tree(private val tag: String) {
        fun d(message: String, vararg args: Any?) = Unit
        fun i(message: String, vararg args: Any?) = Unit
        fun w(message: String, vararg args: Any?) = Unit
        fun w(t: Throwable?, message: String, vararg args: Any?) = Unit
        fun e(message: String, vararg args: Any?) = System.err.println("[$tag] $message")
        fun e(t: Throwable?, message: String? = null, vararg args: Any?) {
            System.err.println("[$tag] ${message ?: t?.message}")
        }
    }
}
