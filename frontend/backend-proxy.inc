# Shared proxy headers for the backend locations of nginx.conf. X-Forwarded-Host keeps the public host:port, so
# the backend builds the OAuth redirect URI (http://<host:port>/login/oauth2/code/google) for this origin.
proxy_http_version 1.1;
proxy_set_header Host $host;
proxy_set_header X-Real-IP $remote_addr;
proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header X-Forwarded-Host $http_host;
