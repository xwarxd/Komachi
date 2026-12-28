package mihon.core.translator

internal object NativeTranslator {

    init {
        System.loadLibrary("translator_jni")
    }

    /** Loads the engine, returning whether it's usable. Must succeed before the other calls. */
    external fun load(): Boolean

    external fun call(method: ByteArray, args: ByteArray): ByteArray?

    external fun progress(): ByteArray?

    external fun cancel()
}
