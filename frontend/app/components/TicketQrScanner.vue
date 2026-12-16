<script setup lang="ts">
import type { CameraDevice } from "html5-qrcode";
import type { BooleanCameraCapability } from "html5-qrcode/camera/core";

const emit = defineEmits<{
  decoded: [value: string];
  error: [message: string];
}>();

const elementId = "ticket-qr-viewfinder";
const cameras = ref<CameraDevice[]>([]);
const selectedCameraId = ref("");
const scannerReady = ref(false);
const cameraActive = ref(false);
const cameraLoading = ref(false);
const torch = shallowRef<BooleanCameraCapability | null>(null);
const torchEnabled = ref(false);
const fileInput = ref<HTMLInputElement | null>(null);
let scanner: import("html5-qrcode").Html5Qrcode | null = null;
let disposed = false;
let lastDecodedText = "";

async function stopCamera() {
  if (!scanner?.isScanning) {
    cameraActive.value = false;
    return;
  }
  try {
    await scanner.stop();
  } catch (caught) {
    emit("error", caught instanceof Error ? caught.message : "Unable to stop the camera.");
  } finally {
    cameraActive.value = false;
    torch.value = null;
    torchEnabled.value = false;
  }
}

async function startCamera() {
  if (!scanner || !selectedCameraId.value || cameraLoading.value) return;
  cameraLoading.value = true;
  try {
    if (scanner.isScanning) await stopCamera();
    await scanner.start(
      selectedCameraId.value,
      { fps: 10, qrbox: { width: 250, height: 250 } },
      (decodedText) => {
        if (decodedText === lastDecodedText) return;
        lastDecodedText = decodedText;
        emit("decoded", decodedText);
      },
      () => {
        lastDecodedText = "";
      },
    );
    if (disposed) {
      await scanner.stop();
      return;
    }
    cameraActive.value = true;
    torch.value = scanner.getRunningTrackCameraCapabilities().torchFeature();
  } catch (caught) {
    emit("error", caught instanceof Error ? caught.message : "Unable to start the camera.");
  } finally {
    cameraLoading.value = false;
  }
}

watch(selectedCameraId, (cameraId, previousId) => {
  if (cameraId && previousId && cameraId !== previousId && cameraActive.value) {
    void startCamera();
  }
});

async function toggleTorch() {
  const capability = torch.value;
  if (!capability?.isSupported()) return;
  try {
    const nextValue = !torchEnabled.value;
    await capability.apply(nextValue);
    torchEnabled.value = nextValue;
  } catch (caught) {
    emit("error", caught instanceof Error ? caught.message : "The camera torch could not be changed.");
  }
}

async function scanImage(event: Event) {
  const input = event.target;
  if (!(input instanceof HTMLInputElement) || !input.files?.[0] || !scanner) return;
  const image = input.files[0];
  input.value = "";
  try {
    await stopCamera();
    emit("decoded", await scanner.scanFile(image, false));
  } catch (caught) {
    emit("error", caught instanceof Error ? caught.message : "No QR code could be read from that image.");
  }
}

onMounted(async () => {
  try {
    const { Html5Qrcode } = await import("html5-qrcode");
    if (disposed) return;
    scanner = new Html5Qrcode(elementId, { verbose: false });
    cameras.value = await Html5Qrcode.getCameras();
    const rearCamera = cameras.value.find((camera) => /back|rear|environment/i.test(camera.label));
    selectedCameraId.value = (rearCamera ?? cameras.value[0])?.id ?? "";
    scannerReady.value = true;
  } catch (caught) {
    emit("error", caught instanceof Error ? caught.message : "Camera access is unavailable.");
    scannerReady.value = true;
  }
});

onBeforeUnmount(async () => {
  disposed = true;
  if (scanner?.isScanning) await scanner.stop();
});
</script>

<template>
  <div class="workspace-stack">
    <div :id="elementId" class="ticket-qr-viewfinder" aria-label="Ticket QR camera viewfinder" />
    <div class="scanner-controls">
      <label v-if="cameras.length" class="scanner-camera-select">
        Camera
        <select v-model="selectedCameraId" :disabled="cameraLoading">
          <option v-for="camera in cameras" :key="camera.id" :value="camera.id">
            {{ camera.label || "Camera" }}
          </option>
        </select>
      </label>
      <button
        v-if="cameraActive && torch?.isSupported()"
        class="button button-secondary"
        type="button"
        @click="toggleTorch"
      >
        {{ torchEnabled ? "Turn torch off" : "Turn torch on" }}
      </button>
      <button
        v-if="!cameraActive"
        class="button"
        type="button"
        :disabled="!scannerReady || !selectedCameraId || cameraLoading"
        @click="startCamera"
      >
        {{ cameraLoading ? "Starting camera…" : scannerReady ? "Start camera" : "Loading camera…" }}
      </button>
      <button
        v-else
        class="button button-secondary"
        type="button"
        :disabled="cameraLoading"
        @click="stopCamera"
      >
        Stop camera
      </button>
      <button
        class="button button-secondary"
        type="button"
        @click="fileInput?.click()"
      >
        Scan QR image
      </button>
      <input
        ref="fileInput"
        class="visually-hidden"
        type="file"
        accept="image/*"
        aria-label="Choose an image containing a ticket QR code"
        @change="scanImage"
      />
    </div>
  </div>
</template>
