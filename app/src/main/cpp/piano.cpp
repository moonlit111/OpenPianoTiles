#include <jni.h>
#include <android/asset_manager_jni.h>
#include <oboe/Oboe.h>
#include <array>
#include <atomic>
#include <cmath>
#include <algorithm>
#include <memory>
#include <mutex>
#include <vector>

namespace {
constexpr int sampleFrames = 8 * 24000, sampleCount = 30, queueSize = 256;
// Immutable after preload. Each new stream can reuse the same recording without a JNI copy.
std::vector<int16_t> bank;
std::mutex bankLock;
struct Sound {
    int epoch, root, delay, duration;
    float step, gain;
};
struct Voice {
    const int16_t* wave = nullptr;
    int delay, remaining;
    float pos, step, gain;
};

// One UI producer, one real-time consumer. All voices and commands are preallocated.
struct Mixer final : oboe::AudioStreamDataCallback {
    std::array<Sound, queueSize> events{};
    std::array<Voice, 128> voices{};
    std::atomic<int> read{0}, write{0}, epoch{1};
    int activeEpoch = 1, rate = 48000;
    int minimum = 0, release = 1;

    void submit(const jint* notes, int count, float volume, float speed) {
        int tail = write.load(std::memory_order_relaxed);
        int head = read.load(std::memory_order_acquire);
        int generation = epoch.load();
        float framesPerMs = rate / (speed * 1000.f);
        // A run of successive notes shouldn't get quieter as the phrase gets longer.
        int chord = 1;
        for (int i = 0, first = 0; i < count; ++i) {
            while (notes[4*i+2] - notes[4*first+2] > 45) ++first;
            chord = std::max(chord, i - first + 1);
        }
        float scale = volume * .65f / std::sqrt(static_cast<float>(chord));
        for (int i = 0; i < count; ++i, notes += 4) {
            const int next = (tail + 1) % queueSize;
            if (next == head) break;
            const int pitch = notes[0];
            const int root = std::clamp((pitch - 20) / 3, 0, sampleCount - 1);
            const float step = (24000.f / rate) * std::exp2((pitch - 21 - root * 3) / 12.f);
            // The score and CC64 decide key duration. The soundboard tail is in real time.
            events[tail] = {generation, root, int(notes[2] * framesPerMs),
                            std::max(minimum, int(notes[3] * framesPerMs)),
                            step, scale * std::sqrt(notes[1] / 100.f)};
            tail = next;
        }
        write.store(tail, std::memory_order_release);
    }

    Voice& freeVoice() {
        Voice* ending = nullptr;
        for (auto& v : voices) {
            if (!v.wave) return v;
            if (v.pos > 0.f && (!ending || v.remaining < ending->remaining)) ending = &v;
        }
        return ending ? *ending : voices.front();
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override {
        auto* out = static_cast<float*>(data);
        std::fill_n(out, frames, 0.f);
        const int generation = epoch.load();
        if (activeEpoch != generation) {
            for (auto& v : voices) v.wave = nullptr;
            activeEpoch = generation;
        }
        int head = read.load(std::memory_order_relaxed);
        const int tail = write.load(std::memory_order_acquire);
        // An early new tap starts immediately. Prior accompaniment retains
        // its scheduled sample offsets, even across a second attack.
        while (head != tail) {
            auto& s = events[head];
            if (s.epoch == generation) {
                auto& v = freeVoice();
                v = {bank.data() + sampleFrames * s.root, s.delay, s.duration, 0, s.step, s.gain};
            }
            head = (head + 1) % queueSize;
        }
        read.store(head, std::memory_order_release);

        for (auto& v : voices) {
            if (!v.wave) continue;
            const int offset = std::min(frames, v.delay);
            v.delay -= offset;
            for (int i = offset; i < frames; ++i) {
                int j = int(v.pos);
                if (j >= sampleFrames - 1 || v.remaining <= -release) {
                    v.wave = nullptr;
                    break;
                }
                float x = v.wave[j] + (v.wave[j+1] - v.wave[j]) * (v.pos - j);
                float env = v.remaining >= 0 ? 1.f : 1.f + float(v.remaining) / release;
                out[i] += x * (v.gain / 32768.f) * env * env * (3.f - 2.f * env);
                v.pos += v.step;
                v.remaining--;
            }
        }
        for (int i = 0; i < frames; ++i) out[i] = std::clamp(out[i], -1.f, 1.f);
        return oboe::DataCallbackResult::Continue;
    }
};

struct Piano {
    std::shared_ptr<Mixer> mixer = std::make_shared<Mixer>();
    std::shared_ptr<oboe::AudioStream> stream;

    bool start(int preset) {
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setUsage(oboe::Usage::Game)
            ->setFormat(oboe::AudioFormat::Float)
            ->setFormatConversionAllowed(true)
            ->setChannelCount(1)
            ->setChannelConversionAllowed(true)
            ->setDataCallback(mixer);
        if (builder.openStream(stream) != oboe::Result::OK) return false;
        mixer->rate = stream->getSampleRate();
        const int minMs[] = {0, 360, 600};
        const int tailMs[] = {320, 1150, 1850};
        mixer->minimum = mixer->rate * minMs[preset] / 1000;
        mixer->release = mixer->rate * tailMs[preset] / 1000;
        stream->setBufferSizeInFrames(stream->getFramesPerBurst() * 2);
        return stream->requestStart() == oboe::Result::OK;
    }
    ~Piano() {
        if (stream) {
            stream->requestStop();
            stream->close();
        }
    }
};
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_openpianotiles_Piano_preload(JNIEnv* env, jobject, jobject assets) {
    std::lock_guard<std::mutex> guard(bankLock);
    if (!bank.empty()) return JNI_TRUE;
    AAssetManager* manager = AAssetManager_fromJava(env, assets);
    if (!manager) return JNI_FALSE;
    std::unique_ptr<AAsset, decltype(&AAsset_close)> file(
        AAssetManager_open(manager, "piano.pcm", AASSET_MODE_STREAMING), AAsset_close);
    constexpr int bytes = sampleFrames * sampleCount * sizeof(int16_t);
    if (!file || AAsset_getLength(file.get()) != bytes) return JNI_FALSE;
    std::vector<int16_t> samples(sampleFrames * sampleCount);
    auto* out = reinterpret_cast<char*>(samples.data());
    int pos = 0;
    while (pos < bytes) {
        int n = AAsset_read(file.get(), out + pos, bytes - pos);
        if (n <= 0) return JNI_FALSE;
        pos += n;
    }
    bank.swap(samples);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_org_openpianotiles_Piano_open(JNIEnv*, jobject, jint resonance) {
    {
        std::lock_guard<std::mutex> guard(bankLock);
        if (bank.empty()) return 0;
    }
    auto piano = std::make_unique<Piano>();
    if (!piano->start(std::clamp(int(resonance), 0, 2))) return 0;
    return reinterpret_cast<jlong>(piano.release());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_openpianotiles_Piano_play(JNIEnv* env, jobject, jlong handle, jintArray tones, jfloat volume, jfloat speed) {
    auto* piano = reinterpret_cast<Piano*>(handle);
    if (!piano) return JNI_FALSE;
    const auto state = piano->stream->getState();
    if (state != oboe::StreamState::Started && state != oboe::StreamState::Starting) return JNI_FALSE;
    jint notes[256];
    const int length = std::min(256, int(env->GetArrayLength(tones)));
    env->GetIntArrayRegion(tones, 0, length, notes);
    piano->mixer->submit(notes, length / 4, volume, speed);
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_org_openpianotiles_Piano_flush(JNIEnv*, jobject, jlong handle) {
    auto* piano = reinterpret_cast<Piano*>(handle);
    if (piano) ++piano->mixer->epoch;
}

extern "C" JNIEXPORT void JNICALL
Java_org_openpianotiles_Piano_close(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Piano*>(handle);
}
