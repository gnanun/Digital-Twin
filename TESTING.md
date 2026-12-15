# Android Test Checklist

Run on an Android device or emulator after building the `android/` app. Record only results that were actually observed.

## Install and map

- [ ] App installs and opens without a blank screen
- [ ] Campus polygons and labels load from `Digital_Twin.kml`
- [ ] `road` and `col` polygons are excluded from destinations
- [ ] Buildings extrude; field, hockey, basketball, and football areas stay flat
- [ ] Search and category filters find the expected KML places
- [ ] 3D/2D and satellite/street controls work
- [ ] Map gestures and recenter work
- [ ] Configured closure lines display; missing emergency coordinates are reported
- [ ] Parking status reflects `campus-config.json`

## Navigation

- [ ] Location consent appears before requesting Android location permission
- [ ] Denied permission and disabled location services show usable messages
- [ ] Weak GPS accuracy is reported
- [ ] Start requests a walking route and displays distance, time, and an instruction
- [ ] Configured closures are excluded where an alternative route is available
- [ ] Off-route movement triggers recalculation; arrival stops navigation
- [ ] Stop clears the route and location updates
- [ ] Offline and routing-service failures leave the map usable
- [ ] Voice guidance speaks; mute stops speech

## Language and privacy

- [ ] English/Kannada switch updates category chips, search hint, start action, and guidance
- [ ] Selected location and destination are disclosed as being sent to the public walking router
- [ ] No location request is made before the user starts navigation
- [ ] No location is saved by the app

## Device record

| Device | Android version | Screen size | Test date | Permission | Map | Route | Notes |
|---|---|---|---|---|---|---|---|
| Untested | Untested | Untested | Untested | Untested | Untested | Untested | Untested |
