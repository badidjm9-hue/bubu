// BUBU — maps / distance-ETA provider interface (Phase 5).
// Zero npm dependencies; uses only Node built-ins (global fetch).
//
// Providers (MAPS_PROVIDER env, default "haversine"):
//   haversine — current behaviour: straight-line distance between two
//               coordinates + duration estimated at 22 km/h in the city.
//               No key, no network, always available. Fares are computed
//               from this distance (per-km pricing in platform_config).
//   google    — Google Maps Platform Directions API (legacy endpoint) /
//               Routes API shape. Needs MAPS_API_KEY (Google Cloud API key
//               with the Directions/Routes API enabled + billing).
//   mapbox    — Mapbox Directions API v5. Needs MAPS_API_KEY (Mapbox public
//               access token; directions work with the public token).
//
// IMPORTANT — sync vs async: the server's request handlers are synchronous,
// so routeDistance() (sync) can only return haversine. When MAPS_PROVIDER
// is google/mapbox, routeDistance() returns the haversine distance and
// logs ONE warning that live routing needs the async path (source:
// "haversine-fallback"). routeDistanceAsync() is the real live-routing
// call: it fetches the provider, parses road distance + duration, and
// falls back to haversine on any provider failure (never throws), logging
// a warning on every such fallback so ops can see a dead provider.
// routeDistanceForFare() is the single fare-path entry point (Phase 7):
// the async fare path calls it instead of routeDistance() — it never
// throws and never blocks a booking. Use it from any future async handler
// / background job; fare-critical paths must keep working when the
// provider is down, so the fallback is deliberate.
//
// WIRING STATUS (Phase 7): the fare handlers in server.js are still
// synchronous, so they still call routeDistance() (haversine). The wiring
// patch (see test-pricing.js header / Phase 7 report) converts them to
// call routeDistanceForFare(). Until that patch lands, setting
// MAPS_PROVIDER alone does not change fares.
//
// MAPS_PROVIDER_URL is a test-only override (test-providers.js points it
// at a local fake server). Never set it in production.
//
// No key is ever invented here: MAPS_API_KEY is empty unless the user sets it.
'use strict';

function mapsConfig() {
  const provider = (process.env.MAPS_PROVIDER || 'haversine').trim().toLowerCase();
  return {
    provider: ['google', 'mapbox'].includes(provider) ? provider : 'haversine',
    apiKey: (process.env.MAPS_API_KEY || '').trim(),
    baseUrlOverride: (process.env.MAPS_PROVIDER_URL || '').trim(),
  };
}

// Public status for /health and logs. NEVER includes the API key.
function getMapsConfig() {
  const c = mapsConfig();
  return { provider: c.provider, configured: c.provider === 'haversine' ? true : !!c.apiKey };
}

// Pure straight-line distance (km) between { latitude, longitude } points.
// Returns null when either point lacks coordinates.
function haversineKm(a, b) {
  if (!a || !b || a.latitude == null || b.latitude == null || a.longitude == null || b.longitude == null) return null;
  const R = 6371, rad = Math.PI / 180;
  const dLat = (b.latitude - a.latitude) * rad, dLng = (b.longitude - a.longitude) * rad;
  const s = Math.sin(dLat / 2) ** 2 + Math.cos(a.latitude * rad) * Math.cos(b.latitude * rad) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(s));
}

function durationFromKm(km) {
  return Math.max(5, Math.round(km / 22 * 60));
}

let warnedFallback = false;

// Synchronous distance/ETA. Always returns { distance_km, duration_minutes, source }.
//   haversine provider: source "haversine".
//   google/mapbox provider: haversine values with source
//   "haversine-fallback" + one console warning (live routing is async-only).
// Returns { distance_km: null, duration_minutes: null, source } when either
// point lacks coordinates.
function routeDistance(origin, destination) {
  const c = mapsConfig();
  const km = haversineKm(origin, destination);
  if (km == null) return { distance_km: null, duration_minutes: null, source: c.provider === 'haversine' ? 'haversine' : 'haversine-fallback' };
  if (c.provider !== 'haversine' && !warnedFallback) {
    warnedFallback = true;
    console.log('[maps] MAPS_PROVIDER=' + c.provider + ' is configured, but the sync fare path uses haversine (live routing is async — see routeDistanceAsync). Set MAPS_PROVIDER=haversine to silence this.');
  }
  return {
    distance_km: Math.round(km * 100) / 100,
    duration_minutes: durationFromKm(km),
    source: c.provider === 'haversine' ? 'haversine' : 'haversine-fallback',
  };
}

function parseGoogleDirections(json) {
  const route = json && json.routes && json.routes[0];
  const leg = route && route.legs && route.legs[0];
  if (!leg || !leg.distance || !leg.duration) return null;
  return { distance_km: Math.round(leg.distance.value / 1000 * 100) / 100, duration_minutes: Math.max(1, Math.round(leg.duration.value / 60)) };
}
function parseMapboxDirections(json) {
  const route = json && json.routes && json.routes[0];
  if (!route || route.distance == null || route.duration == null) return null;
  return { distance_km: Math.round(route.distance / 1000 * 100) / 100, duration_minutes: Math.max(1, Math.round(route.duration / 60)) };
}

function warnFallback(reason) {
  console.error('[maps] live routing failed (' + reason + ') — falling back to haversine; booking continues on straight-line distance.');
}

// Async live routing. Never throws; on any failure returns the haversine
// fallback with source "haversine-fallback" and the provider error attached,
// plus a logged warning (see warnFallback) so a dead/misconfigured provider
// is visible in server logs instead of silently degrading fares.
async function routeDistanceAsync(origin, destination) {
  const c = mapsConfig();
  const fallback = routeDistance(origin, destination);
  if (c.provider === 'haversine' || origin == null || destination == null
    || origin.latitude == null || destination.latitude == null) {
    return { ...fallback, source: 'haversine' };
  }
  // Defence in depth: only finite numbers are ever interpolated into a provider URL.
  if (![origin.latitude, origin.longitude, destination.latitude, destination.longitude].every((x) => typeof x === 'number' && Number.isFinite(x))) return { ...fallback, source: 'haversine' };
  if (!c.apiKey) {
    const error = 'MAPS_API_KEY is not set for MAPS_PROVIDER=' + c.provider;
    warnFallback(error);
    return { ...fallback, source: 'haversine-fallback', error };
  }
  try {
    let url, parse;
    if (c.provider === 'google') {
      url = c.baseUrlOverride
        || ('https://maps.googleapis.com/maps/api/directions/json?origin=' + origin.latitude + ',' + origin.longitude
          + '&destination=' + destination.latitude + ',' + destination.longitude + '&key=' + encodeURIComponent(c.apiKey));
      parse = parseGoogleDirections;
    } else {
      url = c.baseUrlOverride
        || ('https://api.mapbox.com/directions/v5/mapbox/driving/' + origin.longitude + ',' + origin.latitude + ';'
          + destination.longitude + ',' + destination.latitude + '?overview=false&access_token=' + encodeURIComponent(c.apiKey));
      parse = parseMapboxDirections;
    }
    const res = await fetch(url, { signal: AbortSignal.timeout(10000) });
    if (!res.ok) {
      const error = 'Maps provider HTTP ' + res.status;
      warnFallback(error);
      return { ...fallback, source: 'haversine-fallback', error };
    }
    const parsed = parse(await res.json());
    if (!parsed) {
      const error = 'Maps provider returned no route';
      warnFallback(error);
      return { ...fallback, source: 'haversine-fallback', error };
    }
    return { ...parsed, source: c.provider };
  } catch (e) {
    const error = 'Maps provider request failed: ' + (e && e.message ? e.message : e);
    warnFallback(error);
    return { ...fallback, source: 'haversine-fallback', error };
  }
}

// Fare-path entry point (Phase 7). Wraps routeDistanceAsync with a
// belt-and-braces catch so a fare calculation can NEVER throw or block a
// booking: any unexpected error returns the haversine fallback with the
// error attached and a logged warning. Returns { distance_km,
// duration_minutes, source, error? } where source is "google" | "mapbox"
// on a live route, "haversine" when the provider is haversine, and
// "haversine-fallback" when live routing failed. Callers (the async fare
// handlers) must use distance_km/duration_minutes as-is and must NOT
// reject the request when source is "haversine-fallback".
async function routeDistanceForFare(origin, destination) {
  try {
    return await routeDistanceAsync(origin, destination);
  } catch (e) {
    const fallback = routeDistance(origin, destination);
    const error = 'routeDistanceForFare unexpected failure: ' + (e && e.message ? e.message : e);
    warnFallback(error);
    return { ...fallback, source: 'haversine-fallback', error };
  }
}

module.exports = { haversineKm, routeDistance, routeDistanceAsync, routeDistanceForFare, getMapsConfig, mapsConfig };
