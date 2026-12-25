# SkyCast 🌤️

A polished Android weather application built with Kotlin and Jetpack Compose.

## Features
- Current weather, feels-like temperature and WMO condition descriptions
- Hourly forecast and 7-day outlook
- Automatic device location and manual city lookup
- Humidity, wind, pressure, UV index and precipitation probability
- Celsius/Fahrenheit toggle and pull-to-refresh style refresh action
- Responsive Material 3 interface with a dark premium visual style

## Weather data
Forecasts are provided by [Open-Meteo](https://open-meteo.com/). The app calls its Forecast API directly. Free API use is intended for non-commercial use; review the provider's terms before commercial distribution.

## Build
A GitHub Actions workflow builds a debug APK on pushes and manual runs. Open the Actions tab and download the `SkyCast-debug-apk` artifact from a successful run.

## Stack
Kotlin · Jetpack Compose · Material 3 · Google Play Services Location · Open-Meteo API
