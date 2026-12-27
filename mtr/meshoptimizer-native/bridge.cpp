#include <jni.h>
#include <meshoptimizer.h>
#include <algorithm>
#include <vector>

// Eight floats per vertex: position, normal and UV. The returned indices still reference the original vertices.
extern "C" JNIEXPORT jintArray JNICALL Java_org_mtr_mod_render_MeshOptimizer_simplifyNative(
    JNIEnv* env, jclass, jfloatArray vertexArray, jintArray indexArray, jint target, jfloat error, jboolean prune) {
    const jsize vertexFloats = env->GetArrayLength(vertexArray);
    const jsize indexCount = env->GetArrayLength(indexArray);
    if (vertexFloats == 0 || vertexFloats % 8 || indexCount == 0 || indexCount % 3 || target < 3 || target % 3 || target > indexCount) {
        return nullptr;
    }
    std::vector<float> vertices(vertexFloats);
    std::vector<jint> javaIndices(indexCount);
    env->GetFloatArrayRegion(vertexArray, 0, vertexFloats, vertices.data());
    env->GetIntArrayRegion(indexArray, 0, indexCount, javaIndices.data());
    std::vector<unsigned int> indices(indexCount), result(indexCount);
    for (jsize i = 0; i < indexCount; ++i) {
        if (javaIndices[i] < 0 || javaIndices[i] >= vertexFloats / 8) return nullptr;
        indices[i] = static_cast<unsigned int>(javaIndices[i]);
    }
    const float weights[] = {0.5f, 0.5f, 0.5f, 0.75f, 0.75f};
    const unsigned int options = prune ? meshopt_SimplifyPrune : 0;
    const size_t resultCount = meshopt_simplifyWithAttributes(result.data(), indices.data(), indexCount,
        vertices.data(), vertexFloats / 8, 8 * sizeof(float), vertices.data() + 3, 8 * sizeof(float),
        weights, 5, nullptr, target, error, options, nullptr);
    if (resultCount == 0 || resultCount > static_cast<size_t>(indexCount)) return nullptr;
    for (size_t i = 0; i < resultCount; ++i) javaIndices[i] = static_cast<jint>(result[i]);
    jintArray output = env->NewIntArray(static_cast<jsize>(resultCount));
    if (output != nullptr) env->SetIntArrayRegion(output, 0, static_cast<jsize>(resultCount), javaIndices.data());
    return output;
}
