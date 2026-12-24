#include <jni.h>
#include "llama.h"
#include <string>
#include <vector>
#include <algorithm>

static void fail(JNIEnv *env, const char *message) {
    env->ThrowNew(env->FindClass("java/lang/RuntimeException"), message);
}
extern "C" JNIEXPORT jlong JNICALL
Java_org_local_llamachat_MainActivity_openModel(JNIEnv *env, jclass, jbyteArray path) {
    std::string p(env->GetArrayLength(path), '\0');
    env->GetByteArrayRegion(path, 0, p.size(), reinterpret_cast<jbyte *>(p.data()));
    static const bool initialized = [] { llama_backend_init(); return true; }();
    (void) initialized;
    auto params = llama_model_default_params();
    params.n_gpu_layers = 0;
    auto *model = llama_model_load_from_file(p.c_str(), params);
    if (!model) fail(env, "No se pudo cargar el GGUF.");
    return reinterpret_cast<jlong>(model);
}
extern "C" JNIEXPORT void JNICALL
Java_org_local_llamachat_MainActivity_closeModel(JNIEnv *, jclass, jlong handle) {
    if (handle) llama_model_free(reinterpret_cast<llama_model *>(handle));
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_local_llamachat_MainActivity_generate(JNIEnv *env, jclass, jlong handle, jbyteArray input) {
    auto *model = reinterpret_cast<llama_model *>(handle);
    if (!model) { fail(env, "Modelo sin cargar."); return nullptr; }
    std::string prompt(env->GetArrayLength(input), '\0');
    env->GetByteArrayRegion(input, 0, prompt.size(), reinterpret_cast<jbyte *>(prompt.data()));
    auto *vocab = llama_model_get_vocab(model);
    int count = -llama_tokenize(vocab, prompt.data(), prompt.size(), nullptr, 0, false, true);
    if (count <= 0 || count > 1536) { fail(env, "Conversación demasiado larga. Reinicia el chat."); return nullptr; }
    std::vector<llama_token> tokens(count);
    count = llama_tokenize(vocab, prompt.data(), prompt.size(), tokens.data(), tokens.size(), false, true);
    if (count <= 0) { fail(env, "Error al tokenizar."); return nullptr; }
    auto cp = llama_context_default_params();
    cp.n_ctx = 2048;
    cp.n_batch = 512;
    cp.n_threads = 4;
    cp.n_threads_batch = 4;
    auto *ctx = llama_init_from_model(model, cp);
    if (!ctx) { fail(env, "Memoria insuficiente."); return nullptr; }
    bool ok = true;
    for (int i = 0; i < count; i += 512) {
        auto batch = llama_batch_get_one(tokens.data() + i, std::min(512, count - i));
        if (llama_decode(ctx, batch) != 0) { ok = false; break; }
    }
    std::string result;
    auto *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_greedy());
    for (int i = 0; ok && i < 384; ++i) {
        llama_token token = llama_sampler_sample(sampler, ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        char buf[256];
        int n = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, false);
        if (n < 0) { ok = false; break; }
        result.append(buf, n);
        if (llama_decode(ctx, llama_batch_get_one(&token, 1)) != 0) ok = false;
    }
    llama_sampler_free(sampler);
    llama_free(ctx);
    if (!ok) { fail(env, "Error durante la generación."); return nullptr; }
    auto out = env->NewByteArray(result.size());
    if (out) env->SetByteArrayRegion(out, 0, result.size(), reinterpret_cast<const jbyte *>(result.data()));
    return out;
}
