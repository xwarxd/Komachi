#include <dlfcn.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

typedef char *(*call_fn)(const char *method, const char *args);
typedef char *(*progress_fn)(void);
typedef void (*cancel_fn)(void);
typedef void (*free_fn)(char *);

static call_fn engine_call;
static progress_fn engine_progress;
static cancel_fn engine_cancel;
static free_fn engine_free;

// Strings cross as UTF-8 bytes, since JNI's own strings use modified UTF-8, which breaks on emoji
static char *to_c_string(JNIEnv *env, jbyteArray bytes) {
    jsize length = (*env)->GetArrayLength(env, bytes);
    char *string = malloc((size_t) length + 1);
    if (string == NULL) return NULL;
    (*env)->GetByteArrayRegion(env, bytes, 0, length, (jbyte *) string);
    string[length] = '\0';
    return string;
}

static jbyteArray take_engine_string(JNIEnv *env, char *string) {
    if (string == NULL) return NULL;
    jsize length = (jsize) strlen(string);
    jbyteArray bytes = (*env)->NewByteArray(env, length);
    if (bytes != NULL) {
        (*env)->SetByteArrayRegion(env, bytes, 0, length, (const jbyte *) string);
    }
    engine_free(string);
    return bytes;
}

JNIEXPORT jboolean JNICALL
Java_mihon_core_translator_NativeTranslator_load(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    void *library = dlopen("libbubbletl_ffi.so", RTLD_NOW);
    if (library == NULL) return JNI_FALSE;
    engine_call = (call_fn) dlsym(library, "bt_call");
    engine_progress = (progress_fn) dlsym(library, "bt_progress");
    engine_cancel = (cancel_fn) dlsym(library, "bt_cancel");
    engine_free = (free_fn) dlsym(library, "bt_free");
    return engine_call != NULL && engine_progress != NULL && engine_cancel != NULL && engine_free != NULL;
}

JNIEXPORT jbyteArray JNICALL
Java_mihon_core_translator_NativeTranslator_call(JNIEnv *env, jobject thiz, jbyteArray method, jbyteArray args) {
    (void) thiz;
    char *method_string = to_c_string(env, method);
    char *args_string = to_c_string(env, args);
    char *result = NULL;
    if (method_string != NULL && args_string != NULL) {
        result = engine_call(method_string, args_string);
    }
    free(method_string);
    free(args_string);
    return take_engine_string(env, result);
}

JNIEXPORT jbyteArray JNICALL
Java_mihon_core_translator_NativeTranslator_progress(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return take_engine_string(env, engine_progress());
}

JNIEXPORT void JNICALL
Java_mihon_core_translator_NativeTranslator_cancel(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    engine_cancel();
}
