package com.example.falldetector;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.text.format.DateFormat;

import androidx.core.content.ContextCompat;

import java.util.Locale;

public class LocationHelper {

    private static final String FILE = "fallguard_location";

    private static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    private static Location getBestLastKnown(Context context) {
        if (!hasPermission(context)) {
            return null;
        }
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            return null;
        }

        Location best = null;
        try {
            for (String provider : manager.getProviders(true)) {
                Location candidate = manager.getLastKnownLocation(provider);
                if (candidate != null && (best == null || candidate.getTime() > best.getTime())) {
                    best = candidate;
                }
            }
        } catch (SecurityException e) {
            return null;
        }
        return best;
    }

    // Saves the newest known location so it is still available when the phone is
    // locked and Android refuses to hand out location to a background service.
    public static void refreshCache(Context context) {
        Location location = getBestLastKnown(context);
        if (location == null) {
            return;
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putString("lat", String.format(Locale.US, "%.6f", location.getLatitude()))
                .putString("lng", String.format(Locale.US, "%.6f", location.getLongitude()))
                .putLong("time", location.getTime())
                .apply();
    }

    public static String describe(Context context) {
        refreshCache(context);

        SharedPreferences prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        String lat = prefs.getString("lat", null);
        String lng = prefs.getString("lng", null);

        if (lat == null || lng == null) {
            return "Location unavailable.";
        }

        CharSequence when = DateFormat.format("HH:mm", prefs.getLong("time", 0));
        return "Last known location (as of " + when + "): https://maps.google.com/?q=" + lat + "," + lng;
    }
}
