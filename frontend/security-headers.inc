# Security headers of everything nginx serves itself (the SPA). See docs/adr/0012-security-hardening.md.
# Included in every location that serves files: an add_header inside a location replaces ALL the server-level ones,
# so they cannot live at server level. Responses proxied to the backend carry the backend's own headers instead.
#
# Content-Security-Policy:
#   script-src   only our bundles, plus the hash of the one inline script Angular's critical-CSS inliner (beasties)
#                writes into index.html. `npm run check:csp` fails when the build's inline scripts no longer match.
#   style-src    'unsafe-inline' is required: Angular injects component styles as <style> elements at runtime and
#                the build inlines the critical CSS and the Material Symbols @font-face (no nonce support here).
#                fonts.googleapis.com only matters if the build could not inline the icon font CSS (offline build).
#   font-src     Material Symbols from fonts.gstatic.com.
#   img-src      data: (inline SVG/icons) and Google profile pictures.
#   connect-src  the API is same-origin; Google font/avatar hosts are listed because the Angular service worker
#                re-fetches every request it intercepts with fetch(), which the worker's CSP checks as connect-src.
#   form-action  the Google login is a redirect chain started from our origin.
#   upgrade-insecure-requests only when the page was served over HTTPS (see $pf_csp_upgrade in nginx.conf), so
#                plain-http local setups (http://localhost:8081) keep working.
add_header Content-Security-Policy "default-src 'self'; script-src 'self' 'sha256-LMY6wYoFV9I4wWzxaq1N/dTpl4iurQktw706UCHK3vM='; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: https://lh3.googleusercontent.com; connect-src 'self' https://fonts.googleapis.com https://fonts.gstatic.com https://lh3.googleusercontent.com; manifest-src 'self'; worker-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self' https://accounts.google.com; object-src 'none'$pf_csp_upgrade" always;
add_header X-Content-Type-Options "nosniff" always;
# strict-origin-when-cross-origin, except no-referrer on invitation links ($pf_referrer_policy in nginx.conf).
add_header Referrer-Policy $pf_referrer_policy always;
add_header Permissions-Policy "camera=(), microphone=(), geolocation=(), payment=()" always;
add_header Cross-Origin-Opener-Policy "same-origin" always;
add_header X-Frame-Options "DENY" always;
# Empty (not sent) unless the request reached us over HTTPS.
add_header Strict-Transport-Security $pf_hsts always;
