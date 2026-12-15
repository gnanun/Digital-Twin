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

Include browser, MapLibre, KML data, raster basemap, geolocation API, public router, `campus-config.json`, and future local routing graph. Mark public APIs and no-backend privacy boundaries.

## 4. Method

Explain KML parsing, polygon centroid, 12.8 m extrusions, flat feature detection, geolocation, route request, 25 m off-route threshold, 30 m arrival threshold, closure alternative filtering, and speech synthesis.

## 5. Results

Use the test table only after real tests. Record sample destinations, route distances, arrival timing, and device/browser combinations. Label every result Untested or verified.

## 6. Limitations

Public routing depends on internet and OSM coverage, KML outlines are not verified walkable centerlines, GPS accuracy varies, closure data is manual, and voice language support varies by phone.

## 7. Future Work

Verified walking graph, Dijkstra/A*, local Valhalla/OSRM, indoor navigation, dynamic parking integration, production monitoring, accessibility studies, and official campus data verification.
