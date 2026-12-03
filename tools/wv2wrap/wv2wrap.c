/*
 * wv2wrap – WebView2 tarayıcı sürecine komut satırı bayrağı ekleyen küçük aracı (MIT).
 *
 * Neden: Kıyamet launcher'ı (Tauri/wry) WebView2'ye kendi AdditionalBrowserArguments
 * değerini veriyor; WebView2 de bu durumda WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS ortam
 * değişkenini ve ilke kaydını yok sayıyor (tablet logları). Wine'ın Chromium sandbox'ını
 * desteklememesi nedeniyle sayfa çizici süreç ancak --no-sandbox ile başlayabiliyor.
 *
 * Nasıl: WebView2 Fixed Version runtime klasöründe gerçek msedgewebview2.exe,
 * msedgewebview2_real.exe olarak yeniden adlandırılır; bu program onun yerine
 * msedgewebview2.exe adıyla konur. Çalıştırıldığında aynı klasördeki
 * kiyamet-wv2-args.txt dosyasındaki bayrakları, gelen komut satırının program adından
 * hemen sonrasına ekleyip gerçek programı başlatır, bitmesini bekler ve çıkış kodunu
 * aynen döndürür. Runtime dosyalarının içeriği değiştirilmez.
 *
 * Derleme: x86_64-w64-mingw32-gcc -municode -O2 -s -o msedgewebview2.exe wv2wrap.c
 */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <wchar.h>

#define REAL_NAME L"msedgewebview2_real.exe"
#define ARGS_NAME L"kiyamet-wv2-args.txt"

/* Komut satırında program adını (tırnaklı ya da tırnaksız) atlar. */
static const wchar_t *skip_program_name(const wchar_t *cmd)
{
    if (*cmd == L'"') {
        cmd++;
        while (*cmd && *cmd != L'"') cmd++;
        if (*cmd == L'"') cmd++;
    } else {
        while (*cmd && *cmd != L' ' && *cmd != L'\t') cmd++;
    }
    return cmd; /* boşlukla ya da sonla başlar */
}

/* kiyamet-wv2-args.txt'yi (UTF-8, tek satır) okur. */
static wchar_t *read_args(const wchar_t *dir)
{
    wchar_t path[MAX_PATH * 2];
    _snwprintf(path, MAX_PATH * 2, L"%ls\\%ls", dir, ARGS_NAME);
    HANDLE f = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, 0, NULL);
    if (f == INVALID_HANDLE_VALUE) return NULL;
    char buf[4096];
    DWORD n = 0;
    BOOL ok = ReadFile(f, buf, sizeof(buf) - 1, &n, NULL);
    CloseHandle(f);
    if (!ok) return NULL;
    while (n > 0 && (buf[n - 1] == '\n' || buf[n - 1] == '\r' || buf[n - 1] == ' ')) n--;
    buf[n] = 0;
    int wn = MultiByteToWideChar(CP_UTF8, 0, buf, -1, NULL, 0);
    wchar_t *w = HeapAlloc(GetProcessHeap(), 0, wn * sizeof(wchar_t));
    MultiByteToWideChar(CP_UTF8, 0, buf, -1, w, wn);
    return w;
}

int wmain(void)
{
    wchar_t self[MAX_PATH * 2];
    DWORD len = GetModuleFileNameW(NULL, self, MAX_PATH * 2);
    if (!len) return 1;
    wchar_t *slash = wcsrchr(self, L'\\');
    if (!slash) return 1;
    *slash = 0; /* self artık klasör */

    wchar_t real[MAX_PATH * 2];
    _snwprintf(real, MAX_PATH * 2, L"%ls\\%ls", self, REAL_NAME);

    const wchar_t *rest = skip_program_name(GetCommandLineW());
    wchar_t *extra = read_args(self);

    size_t total = wcslen(real) + wcslen(rest) + (extra ? wcslen(extra) : 0) + 16;
    wchar_t *cmd = HeapAlloc(GetProcessHeap(), 0, total * sizeof(wchar_t));
    if (extra && *extra)
        _snwprintf(cmd, total, L"\"%ls\" %ls%ls", real, extra, rest);
    else
        _snwprintf(cmd, total, L"\"%ls\"%ls", real, rest);

    STARTUPINFOW si;
    GetStartupInfoW(&si);
    PROCESS_INFORMATION pi;
    if (!CreateProcessW(real, cmd, NULL, NULL, TRUE, 0, NULL, NULL, &si, &pi))
        return (int)GetLastError();

    WaitForSingleObject(pi.hProcess, INFINITE);
    DWORD code = 0;
    GetExitCodeProcess(pi.hProcess, &code);
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return (int)code;
}
