package com.example.gpsmaps;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.navigationrail.NavigationRailView;

import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Scanner;

public class MainActivity extends AppCompatActivity implements LocationListener {

    private final String[] permissions = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
    };

    private SwipeRefreshLayout swipeRefreshLayout;
    private TextView longitude, latitude, archivaldata, text_network, text_gps, bestprovider, weather;
    private MapView map;
    private MapController mapController;
    private Marker marker;
    private LocationManager locationManager;
    private Location current;

    private final ActivityResultLauncher<String[]> requestMultiplePermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (result.containsValue(true)) startUpdates();
                else toast("Brak zgody na lokalizację");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue("GpsMapsSchoolProject/1.0");
        setContentView(R.layout.activity_main);

        swipeRefreshLayout = findViewById(R.id.swipe);
        longitude = findViewById(R.id.longitude);
        latitude = findViewById(R.id.latitude);
        archivaldata = findViewById(R.id.archivaldata);
        text_network = findViewById(R.id.text_network);
        text_gps = findViewById(R.id.text_gps);
        bestprovider = findViewById(R.id.bestprovider);
        weather = findViewById(R.id.weather);
        map = findViewById(R.id.map);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        map.setTileSource(new XYTileSource("CyclOSM", 0, 20, 256, ".png", new String[]{
                "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
                "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
                "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/"},
                "© OpenStreetMap contributors, CyclOSM"));
        map.setMultiTouchControls(true);
        mapController = (MapController) map.getController();
        mapController.setZoom(16.0);
        mapController.setCenter(new GeoPoint(52.2297, 21.0122));

        marker = new Marker(map);
        marker.setIcon(getDrawable(R.drawable.marker));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setTitle("Tu jesteś");

        swipeRefreshLayout.setOnRefreshListener(() -> {
            startUpdates();
            swipeRefreshLayout.setRefreshing(false);
        });

        NavigationRailView rail = findViewById(R.id.rail);
        rail.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (current == null) toast("Poczekaj na lokalizację");
            else if (id == R.id.menu_sms) sendSms();
            else if (id == R.id.menu_save) saveMap();
            else if (id == R.id.menu_share) share();
            else if (id == R.id.menu_weather) loadWeather();
            return true;
        });

        if (!hasPermission()) requestMultiplePermissionsLauncher.launch(permissions);
    }

    private boolean hasPermission() {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void startUpdates() {
        checkStatus();
        if (!hasPermission()) {
            requestMultiplePermissionsLauncher.launch(permissions);
            return;
        }
        locationManager.removeUpdates(this);
        String bp = locationManager.getBestProvider(new Criteria(), true);
        bestprovider.setText(String.format("Best provider: %s", bp));
        if (bp != null) {
            locationManager.requestLocationUpdates(bp, 1000, 1, this);
            Location last = locationManager.getLastKnownLocation(bp);
            if (last != null) updateMap(last);
        }
    }

    private void checkStatus() {
        setStatus(text_gps, "GPS", locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER));
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        setStatus(text_network, "Internet", nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
    }

    private void setStatus(TextView view, String name, boolean on) {
        view.setText(name + (on ? ": włączony" : ": wyłączony"));
        view.setTextColor(on ? Color.rgb(46, 125, 50) : Color.RED);
    }

    private void updateMap(Location location) {
        current = location;
        latitude.setText(String.format("Latitude: %s", location.getLatitude()));
        longitude.setText(String.format("Longitude: %s", location.getLongitude()));
        archivaldata.append(String.format("%s   :   %s\n", location.getLatitude(), location.getLongitude()));
        GeoPoint point = new GeoPoint(location.getLatitude(), location.getLongitude());
        marker.setPosition(point);
        if (!map.getOverlays().contains(marker)) map.getOverlays().add(marker);
        mapController.animateTo(point);
        map.invalidate();
    }

    private String message() {
        return String.format(Locale.US, "Moja lokalizacja: %.6f, %.6f", current.getLatitude(), current.getLongitude());
    }

    private void sendSms() {
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
        intent.putExtra("sms_body", message());
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Brak aplikacji SMS");
        }
    }

    private void share() {
        Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, message() + "\n" + archivaldata.getText());
        startActivity(Intent.createChooser(intent, "Udostępnij wyniki"));
    }

    private void saveMap() {
        Bitmap bitmap = Bitmap.createBitmap(map.getWidth(), map.getHeight(), Bitmap.Config.ARGB_8888);
        map.draw(new Canvas(bitmap));
        File file = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "mapa_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            toast("Zapisano: " + file.getAbsolutePath());
        } catch (Exception e) {
            toast("Błąd zapisu: " + e.getMessage());
        }
    }

    private void loadWeather() {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%f&longitude=%f&current=temperature_2m,wind_speed_10m",
                current.getLatitude(), current.getLongitude());
        new Thread(() -> {
            String text;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                try (InputStream in = c.getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
                    JSONObject now = new JSONObject(s.useDelimiter("\\A").next()).getJSONObject("current");
                    text = "Pogoda: " + now.getDouble("temperature_2m") + " °C, wiatr "
                            + now.getDouble("wind_speed_10m") + " km/h";
                }
            } catch (Exception e) {
                text = "Pogoda: błąd pobierania";
            }
            String result = text;
            runOnUiThread(() -> weather.setText(result));
        }).start();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        checkStatus();
        if (hasPermission()) startUpdates();
    }

    @Override
    protected void onPause() {
        super.onPause();
        map.onPause();
        locationManager.removeUpdates(this);
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        updateMap(location);
        toast("Location updated");
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) { checkStatus(); }

    @Override
    public void onProviderDisabled(@NonNull String provider) { checkStatus(); }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) { }
}
