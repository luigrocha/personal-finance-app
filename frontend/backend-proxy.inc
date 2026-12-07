# Shared proxy headers for the backend locations of nginx.conf (ADR 0012, security review #5).
# Every forwarding header is set here from what nginx itself saw, or cleared: a value sent by the client never
# reaches the backend. (An empty value makes nginx drop the header.)
proxy_http_version 1.1;
proxy_set_header Host $host;
# RFC 7239: Spring would read it before X-Forwarded-*; the client must not choose it.
proxy_set_header Forwarded "";
proxy_set_header X-Real-IP "";
proxy_set_header X-Forwarded-Prefix "";
# The client address nginx saw: the backend rate limits per X-Forwarded-For. With another proxy in front of nginx,
# use the realip module (set_real_ip_from) so $remote_addr is still the real client.
proxy_set_header X-Forwarded-For $remote_addr;
proxy_set_header X-Forwarded-Proto $scheme;
# The browser's origin host:port (the Host header nginx accepted), so the backend builds the OAuth redirect URI
# (http://<host:port>/login/oauth2/code/google) for this origin. Not $host, which drops the port, and no
# X-Forwarded-Port: inside the container $server_port is 80, not the published port (8081), and Spring would let it
# override the port of X-Forwarded-Host. So the port header is cleared instead.
proxy_set_header X-Forwarded-Host $http_host;
proxy_set_header X-Forwarded-Port "";
