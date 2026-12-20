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
import android.graphics.Color;
import android.util.Size;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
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
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetResolution(new Size(4000, 3000))
                    .build();
                bindSelectedCamera(preview);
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
            Toast.makeText(this, "Unable to check camera availability: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }

        currentLensFacing = nextLensFacing;
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());
        bindSelectedCamera(preview);
    }

    private void bindSelectedCamera(Preview preview) {
        if (cameraProvider == null || imageCapture == null) return;

        CameraSelector selector = new CameraSelector.Builder()
            .requireLensFacing(currentLensFacing)
            .build();

        try {
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, selector, preview, imageCapture);
            status.setText(currentLensFacing == CameraSelector.LENS_FACING_FRONT
                ? "FRONT CAMERA ACTIVE  •  QUALITY PRIORITY"
                : "BACK CAMERA ACTIVE  •  QUALITY PRIORITY");
        } catch (Exception e) {
            status.setText("CAMERA ERROR: " + e.getClass().getSimpleName());
            Toast.makeText(this, "Unable to switch camera: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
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
