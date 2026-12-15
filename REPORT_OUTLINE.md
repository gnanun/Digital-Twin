# Report Outline

## 1. Problem

Describe visitor wayfinding needs, first-time visitor difficulty, outdoor versus future indoor navigation, accessibility, and safety.

## 2. Literature Survey

Use only papers with verifiable publisher or DOI links. Suggested verification steps:

- Search IEEE Xplore/ACM Digital Library for digital twin campus navigation.
- Search university or government publications for accessible wayfinding and open geospatial data.
- Record title, authors, year, DOI/URL, and what was actually used.

Do not add uncited, guessed, or unverifiable papers.

## 3. Architecture

Include the native Android Activity, MapLibre Native, KML data, raster basemap, Android location permission flow, public router, `campus-config.json`, and future local routing graph. Mark public services and explain that route requests send the current position and destination to the public router.

## 4. Method

Explain KML parsing, ring-average destination centers, 12.8 m extrusions, flat feature detection, Android location updates, route request, 25 m off-route threshold, 30 m arrival threshold, closure alternative filtering, and Android text-to-speech.

## 5. Results

Use the test table only after real tests. Record sample destinations, route distances, arrival timing, and Android device/OS combinations. Label every result Untested or verified.

## 6. Limitations

Public routing depends on internet and OSM coverage, KML outlines are not verified walkable centerlines, GPS accuracy varies, closure data is manual, and voice language support varies by phone.

## 7. Future Work

Verified walking graph, Dijkstra/A*, local Valhalla/OSRM, indoor navigation, dynamic parking integration, production monitoring, accessibility studies, and official campus data verification.
