from hmac import compare_digest

from django.conf import settings
from django.http import JsonResponse


def require_hub_pairing(get_response):
    def middleware(request):
        token = settings.HUB_TOKEN
        if token:
            supplied = request.headers.get('Authorization', '').encode()
            expected = f'Bearer {token}'.encode()
            if not compare_digest(supplied, expected):
                return JsonResponse({'error': 'Pair with OffloadX Hub first.'}, status=401)
        return get_response(request)

    return middleware
