#include <jni.h>
#include <stdbool.h>
#include <stddef.h>

extern bool catalog_score(jchar *data, size_t size, size_t count, size_t length);

JNIEXPORT jboolean JNICALL Java_de_schleimos_tv_CatalogRank_score(
        JNIEnv *env, jclass type, jcharArray data, jint count, jint length) {
    if (!data || count < 0 || length <= 0) return JNI_FALSE;
    jsize size = (*env)->GetArrayLength(env, data);
    if (size <= 0 || size > 131072) return JNI_FALSE;
    jchar *values = (*env)->GetCharArrayElements(env, data, NULL);
    if (!values) return JNI_FALSE;
    bool ok = catalog_score(values, size, count, length);
    (*env)->ReleaseCharArrayElements(env, data, values, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
