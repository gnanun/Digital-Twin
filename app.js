const appState = {
  destinations: [],
  selected: null,
  category: "All",
  is3D: true,
  isSatellite: true,
  bounds: null,
  roads: [],
  location: null,
  accuracy: null,
  routeCoordinates: [],
  locationWatch: null,
  navigating: false,
  lastRouteRequest: 0,
  routeInProgress: false,
  language: "en",
  emergencyEntrance: null,
  roadClosures: [],
  parking: {},
  voiceMuted: false
};

if (typeof maplibregl === "undefined") {
  const loadingScreen = document.getElementById("loading");
  const mapError = document.getElementById("error-banner");
  if (loadingScreen) loadingScreen.remove();
  if (mapError) {
    mapError.textContent = "The map library could not load. Check your internet connection and refresh.";
    mapError.hidden = false;
  }
  throw new Error("MapLibre GL JS could not load");
}

let locationMarker = null;

const map = new maplibregl.Map({
  container: "map",
  center: [77.0970, 13.3758],
  zoom: 16.2,
  pitch: 60,
  bearing: -18,
  minZoom: 14,
  maxZoom: 20,
  style: {
    version: 8,
    glyphs: "https://demotiles.maplibre.org/font/{fontstack}/{range}.pbf",
    sources: {
      satellite: {
        type: "raster",
        tileSize: 256,
        maxzoom: 19,
        attribution: "Imagery © Esri, Maxar, Earthstar Geographics, and the GIS User Community",
        tiles: [
          "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
        ]
      }
    },
    layers: [
      { id: "satellite", type: "raster", source: "satellite" }
    ]
  }
});

map.addControl(new maplibregl.NavigationControl({ visualizePitch: true }), "bottom-left");
map.addControl(new maplibregl.ScaleControl({ unit: "metric" }), "bottom-left");

const loading = document.getElementById("loading");
const searchInput = document.getElementById("destination-search");
const clearSearch = document.getElementById("clear-search");
const results = document.getElementById("results");
const destinationName = document.getElementById("destination-name");
const startStop = document.getElementById("start-stop");
const errorBanner = document.getElementById("error-banner");

function showError(message) {
  errorBanner.textContent = message;
  errorBanner.hidden = false;
}

function hideError() {
  errorBanner.hidden = true;
}

function categoryFor(name) {
  const key = name.toLowerCase();
  if (/hospital|medical/.test(key)) return "Hospital";
  if (/engg|polytechnic|nursing|ahs|iti|mba/.test(key)) return "Colleges";
  if (/hostel|obh|nbh|girls hostel|quater/.test(key)) return "Hostels";
  if (/canteen|mess/.test(key)) return "Food";
  if (/parking/.test(key)) return "Parking";
  return "Other";
}

function polygonCentroid(coordinates) {
  const ring = coordinates[0];
  let signedArea = 0;
  let x = 0;
  let y = 0;

  for (let i = 0; i < ring.length - 1; i++) {
    const current = ring[i];
    const next = ring[i + 1];
    const cross = current[0] * next[1] - next[0] * current[1];
    signedArea += cross;
    x += (current[0] + next[0]) * cross;
    y += (current[1] + next[1]) * cross;
  }

  if (Math.abs(signedArea) < 1e-12) {
    const fallbackX = ring.reduce((sum, point) => sum + point[0], 0) / ring.length;
    const fallbackY = ring.reduce((sum, point) => sum + point[1], 0) / ring.length;
    return [fallbackX, fallbackY];
  }

  signedArea *= 0.5;
  return [x / (6 * signedArea), y / (6 * signedArea)];
}

function parseCoordinates(text) {
  return text.trim().split(/\s+/).map((value) => {
    const parts = value.split(",").map(Number);
    return [parts[0], parts[1]];
  });
}

async function loadConfig() {
  try {
    const response = await fetch("./campus-config.json");
    if (!response.ok) return;
    const config = await response.json();
    appState.emergencyEntrance = config.emergencyEntrance || null;
    appState.roadClosures = Array.isArray(config.roadClosures) ? config.roadClosures : [];
    appState.parking = config.parking || {};
  } catch (error) {
    console.warn("campus-config.json is unavailable", error);
  }
}

let parkingMarker = null;

function renderDigitalTwinData() {
  const closureFeatures = appState.roadClosures
    .filter((closure) => Array.isArray(closure.coordinates) && closure.coordinates.length >= 2)
    .map((closure) => ({
      type: "Feature",
      properties: { name: closure.name || "Closed road" },
      geometry: { type: "LineString", coordinates: closure.coordinates }
    }));

  if (!map.getSource("road-closures")) {
    map.addSource("road-closures", {
      type: "geojson",
      data: { type: "FeatureCollection", features: closureFeatures }
    });
  } else {
    map.getSource("road-closures").setData({ type: "FeatureCollection", features: closureFeatures });
  }

  if (!map.getLayer("road-closures")) {
    map.addLayer({
      id: "road-closures",
      type: "line",
      source: "road-closures",
      paint: {
        "line-color": "#d92d20",
        "line-width": 9,
        "line-opacity": 0.95
      }
    });
  }

  const parkingPlace = appState.destinations.find((place) => place.category === "Parking");
  if (parkingPlace) {
    const available = appState.parking.available;
    const capacity = appState.parking.capacity;
    const status = available == null
      ? "Parking availability unavailable"
      : `${available}/${capacity ?? "?"} spaces available`;

    if (!parkingMarker) {
      const element = document.createElement("div");
      element.className = "parking-status";
      element.textContent = status;
      parkingMarker = new maplibregl.Marker({ element })
        .setLngLat(parkingPlace.at)
        .setPopup(new maplibregl.Popup({ offset: 18 }).setText(status))
        .addTo(map);
      element.addEventListener("click", () => parkingMarker.togglePopup());
    } else {
      parkingMarker.setLngLat(parkingPlace.at);
    }
  }
}

function polygonFeatureCoordinates(coordinates) {
  const ring = coordinates.map((point) => [point[0], point[1]]);
  if (ring.length && String(ring[0]) !== String(ring[ring.length - 1])) {
    ring.push(ring[0]);
  }
  return [ring];
}

async function loadCampus() {
  try {
    await loadConfig();
    const response = await fetch("./Digital_Twin.kml");
    if (!response.ok) throw new Error(`KML request failed (${response.status})`);

    const xml = new DOMParser().parseFromString(await response.text(), "application/xml");
    if (xml.querySelector("parsererror")) throw new Error("The KML file could not be parsed");

    const features = [];
    const placemarks = Array.from(xml.getElementsByTagName("Placemark"));

    placemarks.forEach((placemark) => {
      const nameNode = placemark.getElementsByTagName("name")[0];
      const polygonNode = placemark.getElementsByTagName("Polygon")[0];
      if (!nameNode || !polygonNode) return;

      const name = nameNode.textContent.trim();
      const coordinatesNode = polygonNode.getElementsByTagName("coordinates")[0];
      if (!coordinatesNode) return;

      const ring = parseCoordinates(coordinatesNode.textContent);
      if (ring.length < 3) return;

      const polygonCoordinates = polygonFeatureCoordinates(ring);
      if (/^road$/i.test(name)) {
        appState.roads.push(polygonCoordinates[0]);
        return;
      }
      if (/^col$/i.test(name)) return;

      const flat = /^(hockey|basket|football|park|field)$/i.test(name);
      const category = categoryFor(name);

      features.push({
        type: "Feature",
        properties: {
          name,
          category,
          height: flat ? 0.5 : 12.8,
          flat: flat ? 1 : 0
        },
        geometry: { type: "Polygon", coordinates: polygonCoordinates }
      });

      appState.destinations.push({
        name,
        category,
        at: polygonCentroid(polygonCoordinates)
      });
    });

    if (!features.length) throw new Error("No building or ground polygons were found in the KML");

    map.addSource("campus", {
      type: "geojson",
      data: { type: "FeatureCollection", features }
    });

    map.addLayer({
      id: "campus-buildings",
      type: "fill-extrusion",
      source: "campus",
      paint: {
        "fill-extrusion-height": ["get", "height"],
        "fill-extrusion-base": 0,
        "fill-extrusion-color": [
          "match",
          ["get", "category"],
          "Hospital", "#a9d7c7",
          "Colleges", "#d9cba8",
          "Hostels", "#c6b8dd",
          "Food", "#efc08d",
          "Parking", "#b9c4c0",
          "#dfb4a8"
        ],
        "fill-extrusion-opacity": 0.9
      }
    });

    map.addLayer({
      id: "campus-labels",
      type: "symbol",
      source: "campus",
      layout: {
        "text-field": ["get", "name"],
        "text-size": 12,
        "text-anchor": "center",
        "text-allow-overlap": false
      },
      paint: {
        "text-color": "#102019",
        "text-halo-color": "#ffffff",
        "text-halo-width": 1.5
      }
    });

    const emptyLine = { type: "FeatureCollection", features: [] };
    map.addSource("walking-route", { type: "geojson", data: emptyLine });
    map.addLayer({
      id: "walking-route-casing",
      type: "line",
      source: "walking-route",
      paint: {
        "line-color": "#ffffff",
        "line-width": 10,
        "line-opacity": 0.95
      }
    });
    map.addLayer({
      id: "walking-route",
      type: "line",
      source: "walking-route",
      paint: {
        "line-color": "#2457d6",
        "line-width": 6
      }
    });

    map.addSource("building-link", { type: "geojson", data: emptyLine });
    map.addLayer({
      id: "building-link",
      type: "line",
      source: "building-link",
      paint: {
        "line-color": "#2457d6",
        "line-width": 3,
        "line-dasharray": [2, 2]
      }
    });

    appState.destinations.sort((a, b) => a.name.localeCompare(b.name));
    const buildingCount = document.getElementById("building-count");
    if (buildingCount) buildingCount.textContent = appState.destinations.length;
    const destinationParam = new URLSearchParams(window.location.search).get("dest");
    if (destinationParam) {
      const deepLinkPlace = appState.destinations.find(
        (place) => place.name.toLowerCase() === destinationParam.trim().toLowerCase()
      );
      if (deepLinkPlace) selectDestination(deepLinkPlace);
    }
    const bounds = new maplibregl.LngLatBounds();
    features.forEach((feature) => {
      feature.geometry.coordinates[0].forEach((point) => bounds.extend(point));
    });
    appState.bounds = bounds;
    map.fitBounds(bounds, { padding: 70, pitch: 60, bearing: -18, duration: 0 });

    const lowPowerDevice =
      (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4) ||
      (navigator.deviceMemory && navigator.deviceMemory <= 2);
    if (lowPowerDevice) {
      appState.is3D = false;
      map.setPitch(0);
      map.setBearing(0);
      document.getElementById("mode-label").textContent = "2D";
      document.getElementById("mode-toggle").setAttribute("aria-label", "Switch to 3D");
    }

    renderDigitalTwinData();

    map.on("click", "campus-buildings", (event) => {
      const name = event.features[0].properties.name;
      selectDestination(appState.destinations.find((place) => place.name === name));
    });

    map.on("mouseenter", "campus-buildings", () => {
      map.getCanvas().style.cursor = "pointer";
    });
    map.on("mouseleave", "campus-buildings", () => {
      map.getCanvas().style.cursor = "";
    });

    finishLoading();
  } catch (error) {
    console.error(error);
    finishLoading();
    showError("The campus map data could not be loaded. Check that Digital_Twin.kml is in the same folder and refresh.");
  }
}

function finishLoading() {
  loading.classList.add("done");
  window.setTimeout(() => loading.remove(), 220);
}

function selectDestination(place) {
  if (!place) return;
  appState.selected = place;
  destinationName.textContent = place.name;
  startStop.disabled = false;
  document.getElementById("distance").textContent = "—";
  document.getElementById("walking-time").textContent = "—";
  document.getElementById("next-turn").textContent = "Navigation will start in the next stage";
  results.hidden = true;
  searchInput.value = place.name;
  clearSearch.hidden = false;
  map.flyTo({ center: place.at, zoom: 17.5, pitch: 60, duration: 900 });
  updateBuildingLink();
  hideError();
}

function distanceMeters(a, b) {
  const earthRadius = 6371000;
  const lat1 = a[1] * Math.PI / 180;
  const lat2 = b[1] * Math.PI / 180;
  const deltaLat = (b[1] - a[1]) * Math.PI / 180;
  const deltaLng = (b[0] - a[0]) * Math.PI / 180;
  const h = Math.sin(deltaLat / 2) ** 2 +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(deltaLng / 2) ** 2;
  return 2 * earthRadius * Math.asin(Math.sqrt(h));
}

function segmentsIntersect(a, b, c, d) {
  const cross = (p, q, r) =>
    (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0]);

  const abC = cross(a, b, c);
  const abD = cross(a, b, d);
  const cdA = cross(c, d, a);
  const cdB = cross(c, d, b);
  return ((abC >= 0 && abD <= 0) || (abC <= 0 && abD >= 0)) &&
    ((cdA >= 0 && cdB <= 0) || (cdA <= 0 && cdB >= 0)) &&
    !(abC === 0 && abD === 0 && cdA === 0 && cdB === 0);
}

function routeIntersectsClosure(routeCoordinates) {
  for (let i = 1; i < routeCoordinates.length; i++) {
    for (const closure of appState.roadClosures) {
      const points = Array.isArray(closure.coordinates) ? closure.coordinates : [];
      for (let j = 1; j < points.length; j++) {
        if (segmentsIntersect(routeCoordinates[i - 1], routeCoordinates[i], points[j - 1], points[j])) {
          return true;
        }
      }
    }
  }
  return false;
}

function distanceToSegmentMeters(point, start, end) {
  const averageCos = Math.cos(point[1] * Math.PI / 180);
  const px = point[0] * averageCos;
  const py = point[1];
  const sx = start[0] * averageCos;
  const sy = start[1];
  const ex = end[0] * averageCos;
  const ey = end[1];
  const dx = ex - sx;
  const dy = ey - sy;
  if (!dx && !dy) return distanceMeters(point, start);

  const t = Math.max(0, Math.min(1, ((px - sx) * dx + (py - sy) * dy) / (dx * dx + dy * dy)));
  const nearest = [(sx + t * dx) / averageCos, sy + t * dy];
  return distanceMeters(point, nearest);
}

function distanceFromRoute(location) {
  if (appState.routeCoordinates.length < 2) return 0;
  let minimum = Infinity;
  for (let i = 1; i < appState.routeCoordinates.length; i++) {
    minimum = Math.min(
      minimum,
      distanceToSegmentMeters(location, appState.routeCoordinates[i - 1], appState.routeCoordinates[i])
    );
  }
  return minimum;
}

function nearestRoadPoint(destination) {
  let nearest = null;
  let nearestDistance = Infinity;
  appState.roads.forEach((ring) => {
    ring.forEach((point) => {
      const distance = distanceMeters(destination, point);
      if (distance < nearestDistance) {
        nearestDistance = distance;
        nearest = point;
      }
    });
  });
  return nearest;
}

function updateBuildingLink() {
  if (!appState.selected) return;
  const roadPoint = nearestRoadPoint(appState.selected.at);
  if (!roadPoint) {
    map.getSource("building-link").setData({ type: "FeatureCollection", features: [] });
    return;
  }
  map.getSource("building-link").setData({
    type: "Feature",
    properties: {},
    geometry: { type: "LineString", coordinates: [roadPoint, appState.selected.at] }
  });
}

function nextTurnText(route) {
  const step = route.legs && route.legs[0] && route.legs[0].steps
    ? route.legs[0].steps[0]
    : null;
  if (appState.language === "kn") {
    if (!step) return "ಗುರುತಿಸಿದ ಹಾದಿಯಲ್ಲಿ ಮುಂದುವರಿಯಿರಿ";
    const maneuver = step.maneuver || {};
    const type = maneuver.type || "";
    if (type === "arrive") return "ನೀವು ಗಮ್ಯಸ್ಥಾನಕ್ಕೆ ತಲುಪಿದ್ದೀರಿ";
    const modifier = maneuver.modifier || "";
    if (step.name) {
      if (modifier.includes("left")) return `${step.name} ರಸ್ತೆಯಲ್ಲಿ ಎಡಕ್ಕೆ ತಿರುಗಿ`;
      if (modifier.includes("right")) return `${step.name} ರಸ್ತೆಯಲ್ಲಿ ಬಲಕ್ಕೆ ತಿರುಗಿ`;
      return `${step.name} ರಸ್ತೆಯಲ್ಲಿ ಮುಂದುವರಿಯಿರಿ`;
    }
    if (modifier.includes("left")) return "ಎಡಕ್ಕೆ ತಿರುಗಿ";
    if (modifier.includes("right")) return "ಬಲಕ್ಕೆ ತಿರುಗಿ";
    return "ನೇರವಾಗಿ ಮುಂದುವರಿಯಿರಿ";
  }
  if (!step) return "Continue on the marked path";

  const maneuver = step.maneuver || {};
  const modifier = maneuver.modifier ? maneuver.modifier.replace("-", " ") : "";
  const type = maneuver.type || "";
  if (type === "arrive") return "You have arrived";
  if (step.name) return `${type === "turn" ? "Turn " + modifier : "Continue"} on ${step.name}`;
  return modifier ? `Turn ${modifier}` : "Continue straight";
}

function speakGuidance(text) {
  if (appState.voiceMuted || !("speechSynthesis" in window)) return;
  window.speechSynthesis.cancel();
  const utterance = new SpeechSynthesisUtterance(text);
  utterance.lang = appState.language === "kn" ? "kn-IN" : "en-IN";
  utterance.rate = 0.92;
  window.speechSynthesis.speak(utterance);
}

async function requestWalkingRoute(force = false) {
  if (!appState.navigating || !appState.location || !appState.selected) return;
  if (appState.routeInProgress) return;
  if (!force && Date.now() - appState.lastRouteRequest < 5000) return;

  appState.lastRouteRequest = Date.now();
  appState.routeInProgress = true;
  document.getElementById("next-turn").textContent = "Finding walking route…";

  const origin = appState.location;
  const destination = appState.selected.at;
  const url = `https://routing.openstreetmap.de/routed-foot/route/v1/foot/${origin[0]},${origin[1]};${destination[0]},${destination[1]}?overview=full&geometries=geojson&steps=true&alternatives=true`;

  try {
    const response = await fetch(url);
    if (!response.ok) throw new Error(`Router returned ${response.status}`);
    const data = await response.json();
    if (data.code !== "Ok" || !data.routes || !data.routes[0]) {
      throw new Error(data.message || "No walking route found");
    }

    const route = appState.roadClosures.length
      ? data.routes.find((candidate) => !routeIntersectsClosure(candidate.geometry.coordinates))
      : data.routes[0];
    if (!route) throw new Error("No route avoids the configured closed road");
    appState.routeCoordinates = route.geometry.coordinates;
    map.getSource("walking-route").setData({
      type: "Feature",
      properties: {},
      geometry: { type: "LineString", coordinates: appState.routeCoordinates }
    });

    const distance = route.distance;
    document.getElementById("distance").textContent = distance >= 1000
      ? `${(distance / 1000).toFixed(1)} km`
      : `${Math.round(distance)} m`;
    document.getElementById("walking-time").textContent =
      `${Math.max(1, Math.round(distance / 75))} min`;
    const guidance = nextTurnText(route);
    document.getElementById("next-turn").textContent = guidance;
    speakGuidance(guidance);
    updateBuildingLink();
  } catch (error) {
    console.error(error);
    appState.routeCoordinates = [];
    map.getSource("walking-route").setData({ type: "FeatureCollection", features: [] });
    showError("No route was found or the internet/routing service is unavailable. Check your connection and try again.");
  } finally {
    appState.routeInProgress = false;
  }
}

function handleLocation(position) {
  const location = [position.coords.longitude, position.coords.latitude];
  appState.location = location;
  appState.accuracy = position.coords.accuracy;

  if (!locationMarker) {
    const element = document.createElement("div");
    element.className = "location-dot";
    element.setAttribute("aria-label", "Your live location");
    locationMarker = new maplibregl.Marker({ element }).setLngLat(location).addTo(map);
  } else {
    locationMarker.setLngLat(location);
  }

  if (appState.navigating) {
    map.easeTo({ center: location, duration: 700 });

    if (appState.accuracy > 35) {
      showError("GPS is weak. For a safer direction, keep the phone outdoors and wait for accuracy below 35 m.");
    } else {
      hideError();
    }

    if (appState.selected) {
      const arrivalDistance = distanceMeters(location, appState.selected.at);
      if (arrivalDistance <= 30) {
        stopNavigation();
        const arrivalText = appState.language === "kn"
          ? `${appState.selected.name} ಬಳಿ ನೀವು ತಲುಪಿದ್ದೀರಿ`
          : `You have arrived near ${appState.selected.name}`;
        document.getElementById("next-turn").textContent = arrivalText;
        speakGuidance(arrivalText);
        showError(arrivalText);
        return;
      }

      if (!appState.routeCoordinates.length) {
        requestWalkingRoute(true);
      } else if (distanceFromRoute(location) > 25) {
        requestWalkingRoute(true);
      }
    }
  }
}

function locationError(error) {
  const messages = {
    1: "Location permission was denied. Allow location in your browser settings to use live guidance.",
    2: "Your location is unavailable. Check phone location/GPS settings.",
    3: "The location request timed out. Move outdoors and try again."
  };
  showError(messages[error.code] || "Live location could not be obtained.");
}

function startNavigation() {
  if (!appState.selected) return;
  appState.navigating = true;
  startStop.textContent = translations[appState.language].stop;
  startStop.setAttribute("aria-label", "Stop navigation");
  document.getElementById("next-turn").textContent = "Allow location permission";
  updateBuildingLink();

  if (!navigator.geolocation) {
    showError("This browser does not support live location.");
    return;
  }

  appState.locationWatch = navigator.geolocation.watchPosition(
    handleLocation,
    locationError,
    { enableHighAccuracy: true, maximumAge: 3000, timeout: 15000 }
  );
}

function stopNavigation() {
  appState.navigating = false;
  if (appState.locationWatch !== null) {
    navigator.geolocation.clearWatch(appState.locationWatch);
    appState.locationWatch = null;
  }
  startStop.textContent = translations[appState.language].start;
  startStop.setAttribute("aria-label", "Start navigation");
  appState.routeCoordinates = [];
  map.getSource("walking-route").setData({ type: "FeatureCollection", features: [] });
  if (appState.selected) {
    document.getElementById("next-turn").textContent = "Navigation stopped";
  }
}

function renderResults() {
  const query = searchInput.value.trim().toLowerCase();
  const filtered = appState.destinations.filter((place) => {
    const categoryMatches = appState.category === "All" || place.category === appState.category;
    const queryMatches = !query || place.name.toLowerCase().includes(query);
    return categoryMatches && queryMatches;
  });

  results.replaceChildren();
  if (!filtered.length) {
    const message = document.createElement("div");
    message.className = "result-button";
    message.textContent = "No matching campus place";
    results.appendChild(message);
  } else {
    filtered.slice(0, 30).forEach((place) => {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "result-button";
      button.textContent = place.name;

      const category = document.createElement("small");
      category.textContent = place.category;
      button.appendChild(category);
      button.addEventListener("click", () => selectDestination(place));
      results.appendChild(button);
    });
  }
  results.hidden = false;
}

searchInput.addEventListener("input", () => {
  clearSearch.hidden = !searchInput.value;
  renderResults();
});
searchInput.addEventListener("focus", () => {
  renderResults();
});
clearSearch.addEventListener("click", () => {
  searchInput.value = "";
  clearSearch.hidden = true;
  searchInput.focus();
  renderResults();
});

document.querySelectorAll(".category").forEach((button) => {
  button.addEventListener("click", () => {
    document.querySelectorAll(".category").forEach((item) => item.classList.remove("active"));
    button.classList.add("active");
    appState.category = button.dataset.category;
    renderResults();
  });
});

document.getElementById("mode-toggle").addEventListener("click", () => {
  appState.is3D = !appState.is3D;
  map.easeTo({
    pitch: appState.is3D ? 60 : 0,
    bearing: appState.is3D ? -18 : 0,
    duration: 500
  });
  document.getElementById("mode-label").textContent = appState.is3D ? "3D" : "2D";
  document.getElementById("mode-toggle").setAttribute("aria-label", appState.is3D ? "Switch to 2D" : "Switch to 3D");
});

document.getElementById("basemap-toggle").addEventListener("click", () => {
  appState.isSatellite = !appState.isSatellite;
  if (appState.isSatellite) {
    if (!map.getSource("satellite")) {
      map.addSource("satellite", {
        type: "raster",
        tileSize: 256,
        maxzoom: 19,
        attribution: "Imagery © Esri, Maxar, Earthstar Geographics, and the GIS User Community",
        tiles: ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"]
      });
    }
    if (!map.getLayer("satellite")) map.addLayer({ id: "satellite", type: "raster", source: "satellite" }, "campus-buildings");
  } else {
    if (!map.getSource("street")) {
      map.addSource("street", {
        type: "raster",
        tileSize: 256,
        maxzoom: 19,
        attribution: "© OpenStreetMap contributors",
        tiles: ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"]
      });
    }
    if (!map.getLayer("street")) map.addLayer({ id: "street", type: "raster", source: "street" }, "campus-buildings");
  }

  if (appState.isSatellite) {
    map.setLayoutProperty("satellite", "visibility", "visible");
    if (map.getLayer("street")) map.setLayoutProperty("street", "visibility", "none");
  } else {
    map.setLayoutProperty("street", "visibility", "visible");
    if (map.getLayer("satellite")) map.setLayoutProperty("satellite", "visibility", "none");
  }

  document.getElementById("basemap-label").textContent = appState.isSatellite ? "Satellite" : "Street";
  document.getElementById("basemap-toggle").setAttribute("aria-label", appState.isSatellite ? "Switch to street map" : "Switch to satellite map");
});

document.getElementById("recentre").addEventListener("click", () => {
  if (appState.navigating && appState.location) {
    map.flyTo({ center: appState.location, zoom: 17.5, pitch: appState.is3D ? 60 : 0, duration: 700 });
  } else if (appState.selected) {
    map.flyTo({ center: appState.selected.at, zoom: 17.5, pitch: appState.is3D ? 60 : 0, duration: 700 });
  } else if (appState.bounds) {
    map.fitBounds(appState.bounds, { padding: 70, pitch: appState.is3D ? 60 : 0, duration: 700 });
  }
});

startStop.addEventListener("click", () => {
  if (appState.navigating) {
    stopNavigation();
  } else {
    startNavigation();
  }
});

const translations = {
  en: {
    search: "Search campus",
    privacyTitle: "Use live location?",
    privacyCopy: "Location is used only inside this browser for guidance. This app does not send or store your location. Routes are guidance, not for emergencies requiring ambulance services.",
    privacyAccept: "Allow when I start",
    start: "Start",
    stop: "Stop",
    select: "Choose a campus destination",
    destination: "Destination"
  },
  kn: {
    search: "ಕ್ಯಾಂಪಸ್ ಹುಡುಕಿ",
    privacyTitle: "ಪ್ರಸ್ತುತ ಸ್ಥಳ ಬಳಸುವುದೇ?",
    privacyCopy: "ಸ್ಥಳವನ್ನು ಮಾರ್ಗದರ್ಶನಕ್ಕಾಗಿ ಈ ಬ್ರೌಸರ್‌ನಲ್ಲಿ ಮಾತ್ರ ಬಳಸಲಾಗುತ್ತದೆ. ಈ ಅಪ್ಲಿಕೇಶನ್ ನಿಮ್ಮ ಸ್ಥಳವನ್ನು ಸಂಗ್ರಹಿಸುವುದಿಲ್ಲ ಅಥವಾ ಕಳುಹಿಸುವುದಿಲ್ಲ. ಇದು ಮಾರ್ಗದರ್ಶಿ ಮಾತ್ರ; ಆಂಬ್ಯುಲൻസ് ಅಗತ್ಯವಿರುವ ತುರ್ತು ಪರಿಸ್ಥಿತಿಗೆ ಬಳಸಬೇಡಿ.",
    privacyAccept: "ನಾನು ಪ್ರಾರಂಭಿಸಿದಾಗ ಅನುಮತಿಸಿ",
    start: "ಪ್ರಾರಂಭಿಸು",
    stop: "ನಿಲ್ಲಿಸು",
    select: "ಕ್ಯಾಂಪಸ್ ಸ್ಥಳವನ್ನು ಆಯ್ಕೆಮಾಡಿ",
    destination: "ಗಮ್ಯಸ್ಥಾನ"
  }
};

function applyLanguage() {
  const text = translations[appState.language];
  document.documentElement.lang = appState.language === "kn" ? "kn" : "en";
  searchInput.placeholder = text.search;
  document.getElementById("privacy-title").textContent = text.privacyTitle;
  document.getElementById("privacy-copy").textContent = text.privacyCopy;
  document.getElementById("privacy-accept").textContent = text.privacyAccept;

  if (!appState.selected) destinationName.textContent = text.select;
  if (!appState.navigating) startStop.textContent = text.start;
  document.querySelector(".eyebrow").textContent = text.destination;
  document.getElementById("language-label").textContent = appState.language === "en" ? "ಕನ್ನಡ" : "EN";
  document.getElementById("language-toggle").setAttribute(
    "aria-label",
    appState.language === "en" ? "Switch to Kannada" : "Switch to English"
  );
}

document.getElementById("language-toggle").addEventListener("click", () => {
  appState.language = appState.language === "en" ? "kn" : "en";
  applyLanguage();
});

document.getElementById("mute-toggle").addEventListener("click", () => {
  appState.voiceMuted = !appState.voiceMuted;
  document.getElementById("mute-label").textContent = appState.voiceMuted ? "🔇" : "🔊";
  document.getElementById("mute-toggle").setAttribute(
    "aria-label",
    appState.voiceMuted ? "Enable voice guidance" : "Mute voice guidance"
  );
  if (appState.voiceMuted && "speechSynthesis" in window) {
    window.speechSynthesis.cancel();
  }
});

document.getElementById("privacy-accept").addEventListener("click", () => {
  document.getElementById("privacy-notice").hidden = true;
});

document.getElementById("emergency").addEventListener("click", () => {
  if (!appState.emergencyEntrance) {
    showError("Hospital emergency entrance coordinates are not configured yet. Do not use this app for ambulance or emergency services.");
    return;
  }
  const entrance = appState.emergencyEntrance;
  appState.selected = appState.destinations.find((place) => /hospital/i.test(place.name)) || appState.selected;
  if (appState.selected) {
    destinationName.textContent = "Hospital emergency entrance";
    startStop.disabled = false;
  }
  map.flyTo({ center: entrance, zoom: 18.5, pitch: appState.is3D ? 60 : 0, duration: 900 });
  appState.selected = { name: "Hospital emergency entrance", at: entrance, category: "Hospital" };
  startNavigation();
});

document.addEventListener("keydown", (event) => {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    searchInput.focus();
  }
});

const quickNavigate = document.getElementById("quick-navigate");
if (quickNavigate) {
  quickNavigate.addEventListener("click", () => searchInput.focus());
}
const quickRoute = document.getElementById("quick-route");
if (quickRoute) {
  quickRoute.addEventListener("click", () => {
    if (appState.selected) startNavigation();
    else searchInput.focus();
  });
}
const exploreButton = document.getElementById("explore-button");
if (exploreButton) {
  exploreButton.addEventListener("click", () => {
    map.easeTo({ pitch: appState.is3D ? 60 : 0, bearing: -18, zoom: 17, duration: 900 });
  });
}

map.on("load", loadCampus);
map.on("error", (event) => {
  if (!event.error || !String(event.error.message).includes("Glyph")) {
    console.error(event.error);
  }
});

window.addEventListener("offline", () => {
  showError("You appear to be offline. The map and routes may not load until internet returns.");
});
window.addEventListener("online", () => {
  hideError();
});
