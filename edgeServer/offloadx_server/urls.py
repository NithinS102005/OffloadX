from pathlib import Path

from django.conf import settings
from django.conf.urls.static import static
from django.contrib import admin
from django.urls import include, path
from django.views.static import serve


def serve_processed_file(request, file_path):
    response = serve(request, file_path, document_root=Path(settings.MEDIA_ROOT) / 'processed')
    response['Content-Disposition'] = 'attachment'
    response['X-Content-Type-Options'] = 'nosniff'
    return response


urlpatterns = [
    path('admin/', admin.site.urls),
    path('api/', include('core.urls')),
]

if settings.SERVE_LOCAL_MEDIA:
    urlpatterns.append(path('media/processed/<path:file_path>', serve_processed_file))
urlpatterns += static(settings.MEDIA_URL, document_root=settings.MEDIA_ROOT)
