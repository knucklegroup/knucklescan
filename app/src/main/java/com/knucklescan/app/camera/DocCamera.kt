package com.knucklescan.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executor

/**
 * Back-camera controller: preview, still capture, and throttled live frames
 * for the segmentation overlay. Preview is always on; capture and analysis
 * are enabled explicitly.
 */
class DocCamera(context: Context) {
    private val app = context.applicationContext
    private var bound = false
    private var owner: LifecycleOwner? = null
    var frontFacing = false
        private set
    private val controller = LifecycleCameraController(app).apply {
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        setEnabledUseCases(
            CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS,
        )
    }

    private var previewView: PreviewView? = null
    private var fillPreview = true

    fun newPreview(fill: Boolean = true): PreviewView = PreviewView(app).apply {
        controller = this@DocCamera.controller
        fillPreview = fill
        scaleType = scaleFor(fill)
        previewView = this
    }

    /** Cover normally; fit the whole frame when the phone is held sideways. */
    fun setFill(fill: Boolean) {
        fillPreview = fill
        previewView?.scaleType = scaleFor(fill)
    }

    private fun scaleFor(fill: Boolean) = if (fill) {
        PreviewView.ScaleType.FILL_CENTER
    } else {
        PreviewView.ScaleType.FIT_CENTER
    }

    fun bind(owner: LifecycleOwner) {
        this.owner = owner
        if (!bound) {
            controller.bindToLifecycle(owner)
            bound = true
        }
    }

    fun unbind() {
        if (bound) {
            controller.unbind()
            bound = false
        }
    }

    fun setTorch(on: Boolean) {
        try {
            controller.enableTorch(on)
        } catch (_: Exception) {
        }
    }

    /** Swaps front/back camera, rebinding if currently bound. */
    fun flip() {
        val wasBound = bound
        val currentOwner = owner
        if (wasBound) unbind()
        frontFacing = !frontFacing
        controller.cameraSelector = if (frontFacing) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        if (wasBound && currentOwner != null) bind(currentOwner)
    }

    fun takePhoto(
        executor: Executor,
        onPhoto: (Bitmap) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        controller.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        onPhoto(image.toRgbBitmap())
                    } catch (t: Throwable) {
                        onError(t)
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            },
        )
    }

    /**
     * Live frames, at most one every [throttleMs]. The frame is handed over
     * in sensor orientation and closed by the receiver.
     */
    fun analyze(executor: Executor, throttleMs: Long, onFrame: (ImageProxy) -> Unit) {
        var last = 0L
        controller.setImageAnalysisAnalyzer(
            executor,
            ImageAnalysis.Analyzer { image ->
                try {
                    val now = SystemClock.uptimeMillis()
                    if (now - last >= throttleMs) {
                        last = now
                        onFrame(image)
                        return@Analyzer
                    }
                } catch (_: Exception) {
                }
                image.close()
            },
        )
    }

    fun clearAnalyzer() {
        controller.clearImageAnalysisAnalyzer()
    }
}
