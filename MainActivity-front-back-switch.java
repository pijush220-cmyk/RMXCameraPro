package com.rmx.camerapro;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.hardware.camera2.CaptureRequest;
import android.graphics.Color;
import android.util.Size;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.camera2.interop.Camera2Interop;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executor;

public class MainActivity extends ComponentActivity {
    private PreviewView previewView;
    private ImageCapture imageCapture;
    private Camera camera;
    private ProcessCameraProvider cameraProvider;
    private int currentLensFacing = CameraSelector.LENS_FACING_BACK;
    private TextView status;
    private Spinner isoSpinner, shutterSpinner, whiteBalanceSpinner;
    private SeekBar focusSeek, evSeek;
    private TextView focusValue, evValue;
    private int isoValue = 0;
    private long exposureTimeNs = 0L;
    private float focusDiopters = -1f;
    private int whiteBalanceMode = CaptureRequest.CONTROL_AWB_MODE_AUTO;
    private boolean controlsReady = false;
    private int evLower = -6;
    private int evUpper = 6;
    private float evStep = 1f / 3f;
    private static final int REQUEST_CAMERA = 41;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 11, 16));

        LinearLayout top = new LinearLayout(this);
        top.setPadding(18, 12, 18, 12);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = new TextView(this);
        brand.setText("RMX  CAMERA PRO");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(18);
        brand.setLetterSpacing(0.08f);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mode = new TextView(this);
        mode.setText("PHOTO  •  AUTO");
        mode.setTextColor(Color.rgb(255, 193, 7));
        mode.setTextSize(12);
        top.addView(mode);
        root.addView(top);

        previewView = new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new LinearLayout.LayoutParams(-1, 0, 1));

        buildProControls(root);

        LinearLayout info = new LinearLayout(this);
        info.setPadding(18, 10, 18, 10);
        info.setGravity(Gravity.CENTER);
        status = new TextView(this);
        status.setText("CAMERA READY  •  DEVICE CAPABILITIES DETECTED AT RUNTIME");
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(10);
        status.setGravity(Gravity.CENTER);
        info.addView(status);
        root.addView(info);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(14, 10, 14, 24);

        Button gallery = new Button(this);
        gallery.setText("GALLERY");
        gallery.setTextSize(11);
        controls.addView(gallery);

        Button shutter = new Button(this);
        shutter.setText("●");
        shutter.setTextSize(26);
        shutter.setTextColor(Color.BLACK);
        shutter.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255,193,7)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(92, 76);
        sp.setMargins(28, 0, 28, 0);
        controls.addView(shutter, sp);
        shutter.setOnClickListener(v -> takePhoto());

        Button flip = new Button(this);
        flip.setText("FLIP");
        flip.setTextSize(11);
        controls.addView(flip);
        flip.setOnClickListener(v -> switchCamera());
        gallery.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            intent.setType("image/*");
            startActivity(intent);
        });
        root.addView(controls);
        setContentView(root);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindSelectedCamera();
            } catch (Exception e) {
                status.setText("CAMERA ERROR: " + e.getClass().getSimpleName());
                Toast.makeText(this, "Unable to start camera: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

 
    private void switchCamera() {
        if (cameraProvider == null) {
            Toast.makeText(this, "Camera is not ready yet.", Toast.LENGTH_SHORT).show();
            return;
        }

        int nextLensFacing = currentLensFacing == CameraSelector.LENS_FACING_BACK
            ? CameraSelector.LENS_FACING_FRONT
            : CameraSelector.LENS_FACING_BACK;

        CameraSelector nextSelector = new CameraSelector.Builder()
            .requireLensFacing(nextLensFacing)
            .build();

        try {
            if (!cameraProvider.hasCamera(nextSelector)) {
                Toast.makeText(this,
                    nextLensFacing == CameraSelector.LENS_FACING_FRONT
                        ? "Front camera is not available."
                        : "Back camera is not available.",
                    Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (androidx.camera.core.CameraInfoUnavailableException e) {
            Toast.makeText(this, "Unable to check camera availability.", Toast.LENGTH_SHORT).show();
            return;
        }

        currentLensFacing = nextLensFacing;
        bindSelectedCamera();
    }

    private void bindSelectedCamera() {
        if (cameraProvider == null) return;

        CameraSelector selector = new CameraSelector.Builder()
            .requireLensFacing(currentLensFacing).build();

        try {
            Preview.Builder previewBuilder = new Preview.Builder();
            applyManualOptions(new Camera2Interop.Extender<>(previewBuilder));
            Preview preview = previewBuilder.build();
            preview.setSurfaceProvider(previewView.getSurfaceProvider());

            ImageCapture.Builder captureBuilder = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetResolution(new Size(4000, 3000));
            applyManualOptions(new Camera2Interop.Extender<>(captureBuilder));
            imageCapture = captureBuilder.build();

            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, selector, preview, imageCapture);
            controlsReady = true;
            status.setText(currentLensFacing == CameraSelector.LENS_FACING_FRONT
                ? "FRONT CAMERA ACTIVE • PRO CONTROLS"
                : "BACK CAMERA ACTIVE • PRO CONTROLS");
            updateEvRange();
        } catch (Exception e) {
            status.setText("CAMERA ERROR: " + e.getClass().getSimpleName());
            Toast.makeText(this, "Unable to bind camera: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void applyManualOptions(Camera2Interop.Extender<?> extender) {
        if (isoValue > 0 || exposureTimeNs > 0L) {
            // Camera2 manual exposure requires both sensor values when AE is disabled.
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF);
            extender.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY,
                isoValue > 0 ? isoValue : 100);
            extender.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME,
                exposureTimeNs > 0L ? exposureTimeNs : 16666667L);
        }
        if (focusDiopters >= 0f) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_OFF);
            extender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, focusDiopters);
        }
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, whiteBalanceMode);
    }

    private void rebuildCameraWithOptions() {
        if (cameraProvider != null) bindSelectedCamera();
    }

    private void buildProControls(LinearLayout root) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(14, 4, 14, 6);
        panel.setBackgroundColor(Color.rgb(18, 23, 31));

        TextView heading = new TextView(this);
        heading.setText("PRO CONTROLS");
        heading.setTextColor(Color.rgb(255, 193, 7));
        heading.setTextSize(12);
        panel.addView(heading);

        isoSpinner = makeSpinner(panel, "ISO", new String[]{"Auto", "100", "200", "400", "800", "1600", "3200"});
        isoSpinner.setOnItemSelectedListener(new SimpleSelectionListener(position -> {
            int[] values = {0, 100, 200, 400, 800, 1600, 3200};
            isoValue = values[position];
            rebuildCameraWithOptions();
        }));

        shutterSpinner = makeSpinner(panel, "SHUTTER", new String[]{"Auto", "1/1000", "1/500", "1/250", "1/125", "1/60", "1/30", "1/15"});
        shutterSpinner.setOnItemSelectedListener(new SimpleSelectionListener(position -> {
            long[] values = {0L, 1000000L, 2000000L, 4000000L, 8000000L, 16666667L, 33333333L, 66666667L};
            exposureTimeNs = values[position];
            rebuildCameraWithOptions();
        }));

        whiteBalanceSpinner = makeSpinner(panel, "WHITE BALANCE",
            new String[]{"Auto", "Daylight", "Cloudy", "Fluorescent", "Incandescent"});
        whiteBalanceSpinner.setOnItemSelectedListener(new SimpleSelectionListener(position -> {
            int[] values = {
                CaptureRequest.CONTROL_AWB_MODE_AUTO,
                CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
                CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            };
            whiteBalanceMode = values[position];
            rebuildCameraWithOptions();
        }));

        TextView focusLabel = makeLabel("MANUAL FOCUS");
        panel.addView(focusLabel);
        focusValue = makeLabel("Auto focus");
        panel.addView(focusValue);
        focusSeek = new SeekBar(this);
        focusSeek.setMax(100);
        focusSeek.setProgress(0);
        panel.addView(focusSeek);
        focusSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                focusDiopters = progress == 0 ? -1f : (progress / 100f) * 10f;
                focusValue.setText(progress == 0 ? "Auto focus" :
                    String.format(Locale.US, "%.2f diopters", focusDiopters));
            }
            public void onStartTrackingTouch(SeekBar seekBar) {}
            public void onStopTrackingTouch(SeekBar seekBar) { rebuildCameraWithOptions(); }
        });

        TextView evLabel = makeLabel("EV");
        panel.addView(evLabel);
        evValue = makeLabel("0 EV");
        panel.addView(evValue);
        evSeek = new SeekBar(this);
        evSeek.setMax(12);
        evSeek.setProgress(6);
        panel.addView(evSeek);
        evSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int index = evLower + progress;
                float ev = index * evStep;
                evValue.setText(String.format(Locale.US, "%+.1f EV", ev));
                if (fromUser && camera != null && isoValue == 0 && exposureTimeNs == 0L) {
                    camera.getCameraControl().setExposureCompensationIndex(index);
                }
            }
            public void onStartTrackingTouch(SeekBar seekBar) {}
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        root.addView(panel);
    }

    private Spinner makeSpinner(LinearLayout panel, String label, String[] values) {
        TextView title = makeLabel(label);
        panel.addView(title);
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_dropdown_item, values);
        spinner.setAdapter(adapter);
        panel.addView(spinner);
        return spinner;
    }

    private TextView makeLabel(String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextColor(Color.WHITE);
        label.setTextSize(11);
        return label;
    }

    private void updateEvRange() {
        if (camera == null || evSeek == null) return;
        android.util.Range<Integer> range = camera.getCameraInfo()
            .getExposureState().getExposureCompensationRange();
        evLower = range.getLower();
        evUpper = range.getUpper();
        android.util.Rational step = camera.getCameraInfo().getExposureState()
            .getExposureCompensationStep();
        evStep = step != null && step.floatValue() > 0f ? step.floatValue() : 1f;
        evSeek.setMax(Math.max(1, evUpper - evLower));
        int currentIndex = camera.getCameraInfo().getExposureState().getExposureCompensationIndex();
        evSeek.setProgress(Math.max(0, Math.min(evUpper - evLower, currentIndex - evLower)));
        evSeek.setEnabled(isoValue == 0 && exposureTimeNs == 0L);
        evValue.setText(String.format(Locale.US, "EV range: %+.1f to %+.1f",
            evLower * evStep, evUpper * evStep));
    }

    private interface SelectionAction { void onSelected(int position); }

    private static class SimpleSelectionListener implements android.widget.AdapterView.OnItemSelectedListener {
        private final SelectionAction action;
        SimpleSelectionListener(SelectionAction action) { this.action = action; }
        public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
            action.onSelected(position);
        }
        public void onNothingSelected(android.widget.AdapterView<?> parent) {}
    }

    private void takePhoto() {
        if (imageCapture == null) {
            Toast.makeText(this, "Camera is not ready yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String name = "RMX_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RMXCameraPro");
        ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(
            getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build();
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
            @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                Toast.makeText(MainActivity.this, "Photo saved to Pictures/RMXCameraPro", Toast.LENGTH_LONG).show();
            }
            @Override public void onError(ImageCaptureException error) {
                Toast.makeText(MainActivity.this, "Capture failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_CAMERA && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startCamera();
        else Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_LONG).show();
    }
}
