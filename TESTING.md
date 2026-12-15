# Test Checklist

## Map and controls

- [ ] Campus polygons load without blank screen
- [ ] `road` and `col` polygons are not destinations
- [ ] Buildings render at 12.8 m; park, field, hockey, basketball, and football areas remain flat
- [ ] Search returns the expected KML names
- [ ] All/category lists include colleges, hostels, food, parking, and other buildings
- [ ] 3D/2D switch changes pitch
- [ ] Satellite/street switch changes basemap
- [ ] Recentre centers on selected destination or live location

## Location and routing

- [ ] Permission prompt appears
- [ ] Denied permission shows a usable message
- [ ] Weak GPS shows an accuracy warning
- [ ] Start shows live location and route
- [ ] Route follows accessible walking paths
- [ ] Movement more than about 25 m from the route triggers recalculation
- [ ] Arrival triggers within/about 30 m
- [ ] Stop clears navigation and route
- [ ] No internet, no route, and timeout states do not blank the screen

## Digital twin data

- [ ] Closure line appears red
- [ ] Configured closure is represented in the routing alternatives check
- [ ] Parking status is editable in `campus-config.json`
- [ ] Missing coordinates are shown as unconfigured, never guessed

## Voice and language

- [ ] English and Kannada UI switches
- [ ] Voice speaks a turn or arrival
- [ ] Mute cancels and prevents speech
- [ ] Text turn instruction remains visible

## Devices

Record at least two phones and two browsers:

| Device | OS | Browser | Screen size | Test date | Location permission | Route | Map | Notes |
|---|---|---|---|---|---|---|---|---|
| Untested | Untested | Untested | Untested | Untested | Untested | Untested | Untested | Untested |
