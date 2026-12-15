# 3D Digital Twin Campus Guide

This is a no-build-step, mobile-first MapLibre campus guide. It reads `Digital_Twin.kml` in the browser and does not send location or personal data to an application server.

## Run on localhost

Requires Python 3:

```powershell
cd C:\Users\ggnan\campus-guide
python -m http.server 8000
```

Open `http://localhost:8000/`. Browser geolocation is allowed on localhost. Use Chrome or Edge and open DevTools > Sensors to simulate location while developing.

## GitHub Pages

1. Create a GitHub repository and upload the files from this folder.
2. Enable **Settings > Pages > Deploy from a branch**.
3. Choose the `main` branch and `/ (root)`.
4. Open the HTTPS Pages URL after GitHub publishes it.
5. Keep `Digital_Twin.kml`, `campus-config.json`, `index.html`, `styles.css`, and `app.js` at repository root.

MapLibre, satellite imagery, street tiles, font glyphs, and the public walking router require internet. GitHub Pages provides HTTPS, which is required for geolocation on hosted sites.

## Configuration

Edit `campus-config.json`:

```json
{
  "mainGate": null,
  "emergencyEntrance": null,
  "roadClosures": [
    {
      "name": "Example closure",
      "coordinates": [[77.096, 13.376], [77.097, 13.376]]
    }
  ],
  "parking": {
    "available": 12,
    "capacity": 20
  }
}
```

- Replace `null` with real `[longitude, latitude]` only after measurements are verified.
- Closure `coordinates` are real `[longitude, latitude]` line segments along the closed road.
- Parking `available` and `capacity` are manually editable in this prototype.
- Do not invent coordinates or show a closure without field verification.

## QR code

Open `qr.html` in a browser, enter the final GitHub Pages URL, and print the generated QR. Use a link such as:

`https://YOUR-SITE.github.io/REPOSITORY/?dest=hospital`

The `dest` parameter is matched against the exact KML place name, ignoring case.

## External services

- MapLibre GL JS: https://maplibre.org/
- Esri World Imagery: Esri terms and attribution are shown in the map.
- OpenStreetMap: https://www.openstreetmap.org/copyright
- Public OSRM walking router: https://routing.openstreetmap.de/

The public router is suitable for a demo or low-volume testing. It is not a guarantee for high concurrent visitor loads or guaranteed closure avoidance. For production scale, use a maintained hosted routing service or host the Valhalla/OSRM service and provide a verified walkable road graph.
