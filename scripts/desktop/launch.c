// Native Unicode launcher for the portable Windows build. No shell is involved.
#define _UNICODE
#define _WIN32_WINNT 0x0A00
#include <windows.h>
#include <wchar.h>

static int problem(const wchar_t *message) {
    MessageBoxW(NULL, message, L"Ondaliry Music", MB_ICONERROR | MB_OK);
    return 1;
}

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR args, int show) {
    (void)instance; (void)previous; (void)show;
    static wchar_t root[32768], java[32768], command[32768];
    DWORD count = GetModuleFileNameW(NULL, root, 32768);
    if (!count || count >= 32768 || !wcsrchr(root, L'\\')) return problem(L"Caminho do aplicativo inválido.");
    *wcsrchr(root, L'\\') = 0;
    int n = swprintf(java, 32768, L"%ls\\runtime\\bin\\javaw.exe", root);
    if (n < 0 || n >= 32768 || !SetCurrentDirectoryW(root) ||
        GetFileAttributesW(java) == INVALID_FILE_ATTRIBUTES ||
        GetFileAttributesW(L"app.jar") == INVALID_FILE_ATTRIBUTES ||
        GetFileAttributesW(L"mpv\\libmpv-2.dll") == INVALID_FILE_ATTRIBUTES)
        return problem(L"Extraia todo o ZIP em uma pasta local antes de iniciar.");
    const wchar_t *software = GetEnvironmentVariableW(L"ONDALIRY_SOFTWARE", NULL, 0)
        ? L"-Dskiko.renderApi=SOFTWARE" : L"";
    n = swprintf(command, 32768,
        L"\"%ls\" --disable-@files --add-opens=java.base/java.nio=ALL-UNNAMED --add-opens=java.desktop/sun.awt=ALL-UNNAMED "
        L"--add-opens=java.desktop/java.awt.peer=ALL-UNNAMED -Dfile.encoding=UTF-8 "
        L"\"-Dmpv.bundled.path=%ls\\mpv\" %ls -jar app.jar %ls", java, root, software, args);
    if (n < 0 || n >= 32768) return problem(L"Caminho ou link longo demais.");
    STARTUPINFOW info = {0};
    PROCESS_INFORMATION child = {0};
    info.cb = sizeof info;
    if (!CreateProcessW(java, command, NULL, NULL, FALSE, 0, NULL, root, &info, &child))
        return problem(L"Não foi possível iniciar o Java incluído. Confira o pacote e a versão do Windows.");
    CloseHandle(child.hThread);
    WaitForSingleObject(child.hProcess, INFINITE);
    DWORD code = 1;
    GetExitCodeProcess(child.hProcess, &code);
    CloseHandle(child.hProcess);
    if (code != 0) return problem(L"O aplicativo foi encerrado com erro. Tente o modo de compatibilidade.");
    return 0;
}
