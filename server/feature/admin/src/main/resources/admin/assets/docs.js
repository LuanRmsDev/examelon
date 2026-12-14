// Renders the OpenAPI file with the bundled Swagger UI. The file itself is only served to a signed-in admin.
/* global SwaggerUIBundle */
SwaggerUIBundle({
  url: '/admin/api/openapi.yaml',
  dom_id: '#swagger',
  deepLinking: true,
  docExpansion: 'list',
  tagsSorter: 'alpha',
  operationsSorter: 'alpha',
  persistAuthorization: false,
  // The dashboard refuses changes without this header, so "Try it out" adds it to every request.
  requestInterceptor: (req) => { req.headers['X-Examelon-Admin'] = '1'; req.credentials = 'same-origin'; return req; },
  // A signed-out visitor gets a 401 for the spec: say so instead of showing an empty page.
  responseInterceptor: (res) => {
    if (res.url.endsWith('/openapi.yaml') && res.status === 401) {
      document.getElementById('swagger').textContent = 'Sign in to the admin dashboard first, then reload this page.';
    }
    return res;
  },
});
