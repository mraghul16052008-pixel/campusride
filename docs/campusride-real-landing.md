# CampusRide landing (normal app)

The normal Student Web build renders the approved landing at `/` and links to existing Student (`/login`) and Staff/Transport Admin (`/staff/login`) authentication. Parent and operational Staff access should only be added once those identities have real server-backed routes. No credentials, live location, or college records are embedded in this page. The separate read-only Vercel beta is unchanged.

## Local and hosted use

From `apps/student-web`, use Node 24, then `npm ci` and `npm run dev`. Vite proxies `/api` to the local Spring Boot service on port 8080; see the backend README for configuration. Run `npm run lint`, `npm test`, `npm run build`, and `npm run build:beta` before handoff.

Normal deployment uses `dist`, SPA fallback for non-API routes, and the real HTTPS backend under same-origin `/api`. Never use the existing fictional beta configuration as the live host. Before release, verify the actual backend, HTTPS cookies, sign-in, recovery, and protected route access with approved staging accounts. Live GPS is a product requirement, not part of this landing change; do not advertise it as available until the authenticated, authorized feed is connected and verified. The public map illustration never uses real locations.

## Motion and fallback

React and Tailwind keep the landing in the existing app. Scoped CSS and SVG implement the role stack, route, FAQ, and arrival pass. The Three.js shuttle renderer loads separately near the hero when motion and WebGL are available. It renders on demand, caps pixel density, and releases resources when leaving the page. The initially loaded WebP poster is rendered from the closed-rear model and stays available for reduced motion or unavailable/lost WebGL. The shuttle model includes a solid rear panel, a framed window and two taillights. No runtime CDN or modal holding a simulated sign-in is used.

Check desktop and narrow phones with slow, fast, and reversed scroll, keyboard FAQ controls, both sign-in routes, reduced motion, WebGL disabled, and context loss. Check the shuttle rear at pickup, mid-route, and campus.
