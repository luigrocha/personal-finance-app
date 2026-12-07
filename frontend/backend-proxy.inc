# Shared proxy headers for the backend locations of nginx.conf. X-Forwarded-Host keeps the public host:port, so
# the backend builds the OAuth redirect URI (http://<host:port>/login/oauth2/code/google) for this origin.
proxy_http_version 1.1;
proxy_set_header Host $host;
proxy_set_header X-Real-IP $remote_addr;
# The client address nginx saw, never a value the client sent: the backend rate limits per X-Forwarded-For
# (ADR 0012). With another proxy in front of nginx, use the realip module (set_real_ip_from) so $remote_addr is
# still the real client.
proxy_set_header X-Forwarded-For $remote_addr;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header X-Forwarded-Host $http_host;
