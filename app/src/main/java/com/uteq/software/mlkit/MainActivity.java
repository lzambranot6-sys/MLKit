package com.uteq.software.mlkit;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceContour;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.PointF;
import com.google.mlkit.vision.face.FaceLandmark;

import java.io.IOException;
import java.util.List;

public class MainActivity extends AppCompatActivity implements OnSuccessListener<Text>, OnFailureListener {
    public static int REQUEST_CAMERA = 111;
    public static int REQUEST_GALLERY = 222;
    public Bitmap mSelectedImage;
    public ImageView mImageView;
    public TextView txtResults;
    BarcodeScanner scanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        mImageView = findViewById(R.id.image_view);
        txtResults = findViewById(R.id.txtresults);

        if(checkSelfPermission(Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA},100);

        scanner = BarcodeScanning.getClient();
    }
    public void abrirGaleria (View view){
        Intent i = new Intent(Intent.ACTION_PICK,
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(i, REQUEST_GALLERY);
    }

    public void abrirCamera (View view){
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        startActivityForResult(intent, REQUEST_CAMERA);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && null != data) {
            try {
                if (requestCode == REQUEST_CAMERA)
                    mSelectedImage = (Bitmap) data.getExtras().get("data");
                else
                    mSelectedImage = MediaStore.Images.Media.getBitmap(getContentResolver(), data.getData());
                mImageView.setImageBitmap(mSelectedImage);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public void OCRfx(View v) {
        InputImage image = InputImage.fromBitmap(mSelectedImage, 0);
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(image)
                .addOnSuccessListener(this)
                .addOnFailureListener(this);
    }

    public void getPlacaFx(View v) {
        if (mSelectedImage == null) {
            txtResults.setText("Primero selecciona una imagen");
            return;
        }

        InputImage image = InputImage.fromBitmap(mSelectedImage, 0);
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(image)
                .addOnSuccessListener(text -> {
                    Rect boxPlaca = buscarBoundingBoxPlaca(text);
                    if (boxPlaca == null) {
                        txtResults.setText("No se detectó ninguna placa ecuatoriana");
                        // Restauramos la imagen original sin dibujo
                        mImageView.setImageBitmap(mSelectedImage);
                    } else {
                        txtResults.setText("Placa detectada, marcada en la imagen");
                        Bitmap bitmapConRectangulo = dibujarRectangulo(mSelectedImage, boxPlaca);
                        mImageView.setImageBitmap(bitmapConRectangulo);
                    }
                })
                .addOnFailureListener(e -> txtResults.setText("Error: " + e.getMessage()));
    }

    private Rect buscarBoundingBoxPlaca(Text text) {
        Pattern patronPlaca = Pattern.compile("[A-Z]{3}-?\\d{3,4}");

        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                String lineaLimpia = line.getText().toUpperCase().replace(" ", "");
                Matcher matcherLinea = patronPlaca.matcher(lineaLimpia);
                if (matcherLinea.find() && line.getBoundingBox() != null) {
                    // Si la línea completa hace match, usamos su bounding box
                    return line.getBoundingBox();
                }

                // Si no, revisamos elemento por elemento (a veces el OCR separa la placa en pedazos)
                for (Text.Element element : line.getElements()) {
                    String elementoLimpio = element.getText().toUpperCase();
                    Matcher matcherElemento = patronPlaca.matcher(elementoLimpio);
                    if (matcherElemento.find() && element.getBoundingBox() != null) {
                        return element.getBoundingBox();
                    }
                }
            }
        }
        return null;
    }

    // Dibuja un rectángulo rojo sobre una COPIA del bitmap original (no modifica el original)
    private Bitmap dibujarRectangulo(Bitmap original, Rect box) {
        Bitmap copia = original.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(copia);

        Paint paint = new Paint();
        paint.setColor(Color.RED);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f);

        canvas.drawRect(box, paint);
        return copia;
    }

    @Override
    public void onSuccess(Text text) {
        List<Text.TextBlock> blocks = text.getTextBlocks();
        String resultados="";
        if (blocks.size() == 0) {
            resultados = "No hay Texto";
        }else{
            for (int i = 0; i < blocks.size(); i++) {
                List<Text.Line> lines = blocks.get(i).getLines();
                for (int j = 0; j < lines.size(); j++) {
                    List<Text.Element> elements = lines.get(j).getElements();
                    for (int k = 0; k < elements.size(); k++) {
                        resultados = resultados + elements.get(k).getText() + " ";
                    }
                    resultados=resultados + "\n";
                }
            }
        }
        txtResults.setText(resultados);
    }

    @Override
    public void onFailure(@NonNull Exception e) {

    }

    public void Rostrosfx(View v) {
        if (mSelectedImage == null) {
            txtResults.setText("Primero selecciona una imagen");
            return;
        }

        InputImage image = InputImage.fromBitmap(mSelectedImage, 0);
        FaceDetectorOptions options =
                new FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                        .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                        .build();
        FaceDetector detector = FaceDetection.getClient(options);
        detector.process(image)
                .addOnSuccessListener(new OnSuccessListener<List<Face>>() {
                    @Override
                    public void onSuccess(List<Face> faces) {
                        Bitmap bitmap = mSelectedImage.copy(Bitmap.Config.ARGB_8888, true);
                        Canvas canvas = new Canvas(bitmap);

                        Paint paintBox = new Paint();
                        paintBox.setColor(Color.RED);
                        paintBox.setStrokeWidth(5);
                        paintBox.setStyle(Paint.Style.STROKE);

                        Paint paintContorno = new Paint();
                        paintContorno.setColor(Color.GREEN);
                        paintContorno.setStrokeWidth(4);
                        paintContorno.setStyle(Paint.Style.STROKE);

                        Paint paintLandmark = new Paint();
                        paintLandmark.setColor(Color.YELLOW);
                        paintLandmark.setStyle(Paint.Style.FILL);

                        for (Face rostro : faces) {
                            canvas.drawRect(rostro.getBoundingBox(), paintBox);

                            for (FaceContour contorno : rostro.getAllContours()) {
                                List<PointF> puntos = contorno.getPoints();
                                for (int i = 0; i < puntos.size() - 1; i++) {
                                    PointF p1 = puntos.get(i);
                                    PointF p2 = puntos.get(i + 1);
                                    canvas.drawLine(p1.x, p1.y, p2.x, p2.y, paintContorno);
                                }
                            }

                            for (FaceLandmark landmark : rostro.getAllLandmarks()) {
                                PointF pos = landmark.getPosition();
                                canvas.drawCircle(pos.x, pos.y, 8f, paintLandmark);
                            }
                        }

                        mImageView.setImageBitmap(bitmap);
                    }
                })
                .addOnFailureListener(e -> txtResults.setText("Error: " + e.getMessage()));
    }

    public void QRcodes(View  v) {
        txtResults.setText("");
        InputImage image = InputImage.fromBitmap(mSelectedImage, 0);

        scanner.process(image)
                .addOnSuccessListener(new OnSuccessListener<List<Barcode>>() {
                    @Override
                    public void onSuccess(List<Barcode> barcodes) {
                        for (Barcode barcode : barcodes)
                            txtResults.append(readCode(barcode) + "\n");
                    }
                })
                .addOnFailureListener(this);
    }

    public String readCode(Barcode barcode){

        String resultado="";
        switch (barcode.getValueType()) {
            case Barcode.TYPE_WIFI:
                resultado = "ssid: " + barcode.getWifi().getSsid() + "\n" +
                        "password: " + barcode.getWifi().getPassword();
                break;
            case Barcode.TYPE_URL:
                resultado = "title: " + barcode.getUrl().getTitle() + "\n" +
                        "url: " + barcode.getUrl().getUrl();
                break;
            case Barcode.TYPE_CONTACT_INFO:
                resultado = "name: " + barcode.getContactInfo().getName().getFormattedName() + "\n" +
                        "phone: " + barcode.getContactInfo().getPhones().get(0).getNumber();
                break;
            case Barcode.TYPE_SMS:
                resultado = "message: " + barcode.getSms().getMessage() + "\n" +
                        "number: " + barcode.getSms().getPhoneNumber();
                break;
            case Barcode.TYPE_EMAIL:
                resultado = "email: " + barcode.getEmail().getAddress() + "\n" +
                        "subject: " + barcode.getEmail().getSubject() + "\n" +
                        "body: " + barcode.getEmail().getBody();
                break;
            case Barcode.TYPE_GEO:
                resultado = "lat: " + barcode.getGeoPoint().getLat() + "\n" +
                        "lng: " + barcode.getGeoPoint().getLng();
                break;
            case Barcode.TYPE_TEXT:
                resultado = "text: " + barcode.getDisplayValue();
                break;
            case Barcode.TYPE_PRODUCT:
                resultado = "product: " + barcode.getDisplayValue();
                break;
            case Barcode.TYPE_PHONE:
                resultado = "phone: " + barcode.getPhone().getNumber();
                break;
            case Barcode.TYPE_CALENDAR_EVENT:
                resultado = "event: " + barcode.getCalendarEvent().getSummary();
                break;
            case Barcode.TYPE_DRIVER_LICENSE:
                resultado = "license: " + barcode.getDriverLicense().getLicenseNumber();
                break;
            case Barcode.TYPE_UNKNOWN:
                resultado = "unknown: " + barcode.getRawValue();
                break;
            default:
                resultado = barcode.getRawValue();
                break;
        }
        return resultado;
    }

}