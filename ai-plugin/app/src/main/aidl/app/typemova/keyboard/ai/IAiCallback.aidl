package app.typemova.keyboard.ai;

oneway interface IAiCallback {
    void onResult(int requestId, String text);
    void onError(int requestId, int code, String message);
}
