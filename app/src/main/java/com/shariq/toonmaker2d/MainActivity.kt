package com.shariq.toonmaker2d

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.media.*
import android.os.*
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

class MainActivity : AppCompatActivity() {

    private lateinit var stage: CartoonStageView
    private lateinit var tvStatus: TextView
    private lateinit var btnRec: Button
    private lateinit var btnSave: Button
    private lateinit var btnRatio: Button
    private lateinit var btnDuration: Button

    private var recordSeconds = 10
    private var isRecording = false
    private var tempVideoFile: File? = null
    private var rewardedAd: RewardedAd? = null
    private val testRewardedId = "ca-app-pub-3940256099942544/5224354917"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#0F172A"))
            }

            // Top Studio Bar
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(24, 24, 24, 24)
                setBackgroundColor(Color.parseColor("#1E293B"))
            }
            val title = TextView(this).apply {
                text = "🎬 2D Toon Maker"
                setTextColor(Color.parseColor("#FACC15"))
                textSize = 16f
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            btnRatio = Button(this).apply { text = "16:9" }
            btnDuration = Button(this).apply { text = "10s" }
            btnRec = Button(this).apply {
                text = "● REC"
                setBackgroundColor(Color.parseColor("#DC2626"))
                setTextColor(Color.WHITE)
            }
            topBar.addView(title); topBar.addView(btnRatio); topBar.addView(btnDuration); topBar.addView(btnRec)

            // Status Bar
            val statusBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(24, 12, 24, 12)
            }
            tvStatus = TextView(this).apply {
                text = "तैयार (कैरेक्टर को उंगली से हिलाएं)"
                setTextColor(Color.LTGRAY)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            btnSave = Button(this).apply {
                text = "⬇️ Save"
                visibility = View.GONE
                setBackgroundColor(Color.parseColor("#16A34A"))
                setTextColor(Color.WHITE)
            }
            statusBar.addView(tvStatus); statusBar.addView(btnSave)

            // 60 FPS Cartoon Stage
            stage = CartoonStageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            }

            // Bottom Character Action Controls
            val botBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(12, 16, 12, 16)
                setBackgroundColor(Color.parseColor("#1E293B"))
            }
            fun makeActBtn(label: String, onClick: () -> Unit): Button {
                return Button(this).apply {
                    text = label
                    textSize = 11f
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                    setOnClickListener { onClick() }
                }
            }
            botBar.addView(makeActBtn("🧍 खड़ा") { stage.action = CartoonStageView.Action.IDLE })
            botBar.addView(makeActBtn("🚶 चलो") { stage.action = CartoonStageView.Action.WALK })
            botBar.addView(makeActBtn("👋 हेलो") { stage.action = CartoonStageView.Action.WAVE })
            botBar.addView(makeActBtn("⬆️ कूदो") { stage.action = CartoonStageView.Action.JUMP })
            botBar.addView(makeActBtn("🗣️ बोलो") { stage.action = CartoonStageView.Action.TALK })
            botBar.addView(makeActBtn("🔄 पलटो") { stage.flip = !stage.flip })

            root.addView(topBar); root.addView(statusBar); root.addView(stage); root.addView(botBar)
            setContentView(root)

            try {
                MobileAds.initialize(this) {}
                loadRewardedAd()
            } catch (e: Exception) {}

            btnRatio.setOnClickListener {
                stage.isVertical916 = !stage.isVertical916
                btnRatio.text = if (stage.isVertical916) "9:16" else "16:9"
                stage.invalidate()
            }
            btnDuration.setOnClickListener {
                recordSeconds = if (recordSeconds == 10) 5 else 10
                btnDuration.text = "${recordSeconds}s"
            }
            btnRec.setOnClickListener { if (isRecording) stopRecording() else checkMicAndStart() }
            btnSave.setOnClickListener { showAdAndSaveVideo() }

        } catch (e: Exception) {
            setContentView(TextView(this).apply {
                text = "Error: ${e.message}"
                setPadding(40, 80, 40, 40)
            })
        }
    }
    private fun loadRewardedAd() {
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(this, testRewardedId, adRequest, object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewardedAd = ad }
            override fun onAdFailedToLoad(err: LoadAdError) { rewardedAd = null }
        })
    }

    private fun checkMicAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        startRecording()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            Toast.makeText(this, "माइक की परमिशन ज़रूरी है", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startRecording() {
        isRecording = true
        stage.isRecording = true
        btnRec.text = "■ STOP"
        btnSave.visibility = View.GONE

        val outFile = File(cacheDir, "toon_export_${System.currentTimeMillis()}.mp4")
        tempVideoFile = outFile

        Thread {
            try {
                val fps = 20
                val totalFrames = recordSeconds * fps
                val sampleBmp = stage.captureCurrentFrame()
                val width = (sampleBmp.width / 2) * 2
                val height = (sampleBmp.height / 2) * 2

                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val inputSurface = codec.createInputSurface()
                codec.start()

                val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                var trackIndex = -1
                var muxerStarted = false
                val bufferInfo = MediaCodec.BufferInfo()

                val minBuf = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
                val audioBuf = ShortArray(minBuf)
                audioRecord.startRecording()

                for (i in 0 until totalFrames) {
                    if (!isRecording) break
                    val frameStart = System.currentTimeMillis()

                    val read = audioRecord.read(audioBuf, 0, audioBuf.size)
                    if (read > 0) {
                        var sum = 0.0
                        for (s in 0 until read) sum += (audioBuf[s] * audioBuf[s]).toDouble()
                        stage.micAmplitude = (Math.sqrt(sum / read) / 180.0).toFloat()
                    }

                    runOnUiThread {
                        val secLeft = recordSeconds - (i / fps)
                        tvStatus.text = "🔴 रिकॉर्डिंग... ${secLeft}s बाकी"
                    }

                    val bmp = stage.captureCurrentFrame()
                    val scaled = Bitmap.createScaledBitmap(bmp, width, height, true)
                    val canvas = inputSurface.lockCanvas(null)
                    canvas.drawBitmap(scaled, 0f, 0f, null)
                    inputSurface.unlockCanvasAndPost(canvas)

                    drainEncoder(codec, muxer, bufferInfo, false, { trackIndex }, { idx -> trackIndex = idx }, { muxerStarted }, { started -> muxerStarted = started })

                    val elapsed = System.currentTimeMillis() - frameStart
                    val sleepTime = (1000L / fps) - elapsed
                    if (sleepTime > 0) Thread.sleep(sleepTime)
                }

                audioRecord.stop()
                audioRecord.release()
                stage.micAmplitude = 0f

                codec.signalEndOfInputStream()
                drainEncoder(codec, muxer, bufferInfo, true, { trackIndex }, { idx -> trackIndex = idx }, { muxerStarted }, { started -> muxerStarted = started })

                codec.stop()
                codec.release()
                if (muxerStarted) muxer.stop()
                muxer.release()

                runOnUiThread {
                    isRecording = false
                    stage.isRecording = false
                    btnRec.text = "● REC"
                    tvStatus.text = "✅ वीडियो तैयार है! सेव करने के लिए Save दबाएं"
                    btnSave.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                runOnUiThread {
                    isRecording = false
                    stage.isRecording = false
                    btnRec.text = "● REC"
                    tvStatus.text = "त्रुटि: ${e.message}"
                }
            }
        }.start()
    }
    private fun drainEncoder(
        codec: MediaCodec, muxer: MediaMuxer, info: MediaCodec.BufferInfo, endOfStream: Boolean,
        getTrack: () -> Int, setTrack: (Int) -> Unit,
        isStarted: () -> Boolean, setStarted: (Boolean) -> Unit
    ) {
        while (true) {
            val outIndex = codec.dequeueOutputBuffer(info, 5000)
            if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                setTrack(muxer.addTrack(codec.outputFormat))
                muxer.start()
                setStarted(true)
            } else if (outIndex >= 0) {
                val encodedData: ByteBuffer = codec.getOutputBuffer(outIndex) ?: continue
                if (info.size != 0 && isStarted()) {
                    encodedData.position(info.offset)
                    encodedData.limit(info.offset + info.size)
                    muxer.writeSampleData(getTrack(), encodedData, info)
                }
                codec.releaseOutputBuffer(outIndex, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun stopRecording() {
        isRecording = false
    }

    private fun showAdAndSaveVideo() {
        val ad = rewardedAd
        if (ad != null) {
            ad.show(this) {
                saveVideoToGallery()
                loadRewardedAd()
            }
        } else {
            saveVideoToGallery()
            loadRewardedAd()
        }
    }

    private fun saveVideoToGallery() {
        val file = tempVideoFile ?: return
        try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "2D_Toon_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/2DToonMaker")
                }
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return
            contentResolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input -> input.copyTo(out) }
            }
            Toast.makeText(this, "🎉 वीडियो आपकी गैलरी में सेव हो गई!", Toast.LENGTH_LONG).show()
            btnSave.visibility = View.GONE
        } catch (e: Exception) {
            Toast.makeText(this, "सेव करने में दिक्कत: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
