#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <inttypes.h>
#include <stdio.h>

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>

typedef struct TreeNode{
    int64_t data;
    uintptr_t left;
    uintptr_t right;
}TreeNode;

void printTreeJson(HANDLE hProcess, uintptr_t nodeAddr, int depth){
    if(nodeAddr == 0) {
        printf("null");
        return;
    }

    if (depth > 64) {
        fprintf(stderr, "Uyari: Maksimum derinlik (64) asildi!\n");
        printf("null");
        return;
    }

    TreeNode localNode;
    SIZE_T bytesRead = 0;
    if(!ReadProcessMemory(hProcess, (LPCVOID)nodeAddr, &localNode, sizeof(TreeNode), &bytesRead)
            || bytesRead != sizeof(TreeNode)) {
            fprintf(stderr, "Hata: 0x%llx adresindeki dugum verisi okunamadi (Kod: %lu)\n",(unsigned long long)nodeAddr, (unsigned long)GetLastError());
            printf("null");
            return;
    }

    printf("{\"data\":%lld,\"addr\":\"0x%llx\",\"left\":",
           (long long)localNode.data,
           (unsigned long long)nodeAddr);

    printTreeJson(hProcess, localNode.left, depth + 1);

    printf(",\"right\":");

    printTreeJson(hProcess, localNode.right, depth + 1);

    printf("}");
}

int main(int argc, char *argv[]){
    setvbuf(stdout, NULL, _IONBF, 0);

    if(argc < 3){
        fprintf(stderr, "Kullanim: %s <pid> <root_ptr_hex>\n", argv[0]);
        return 1;
    }

    char *endPid = NULL;
    unsigned long pidVal = strtoul(argv[1], &endPid, 10);
    if(argv[1][0] == '\0' || *endPid != '\0' || pidVal == 0){
        fprintf(stderr, "Hata: Gecersiz PID -> %s\n", argv[1]);
        return 1;
    }
    DWORD pid = (DWORD)pidVal;

    char *endAddr = NULL;
    unsigned long long addrVal = strtoull(argv[2], &endAddr, 0);
    if(argv[2][0] == '\0' || *endAddr != '\0' || addrVal == 0){
        fprintf(stderr, "Hata: Gecersiz adres -> %s\n", argv[2]);
        return 1;
    }

    uintptr_t rootPtrAddr = (uintptr_t)addrVal;

    HANDLE hProcess = OpenProcess(PROCESS_VM_READ, FALSE, pid);
    if(hProcess == NULL){
        DWORD err = GetLastError();
        fprintf(stderr, "Hata: OpenProcess basarisiz (PID: %lu, Kod: %lu)\n",
                (unsigned long)pid, (unsigned long)err);
        return 1;
    }

    printf("READY\n");

    char line[64];
    while (fgets(line, sizeof(line), stdin) != NULL) {
        char cmd[16];
        if (sscanf(line, "%15s", cmd) != 1) {
            continue;
        }

        if (strcmp(cmd, "READ") == 0) {
            uintptr_t rootNodeAddr = 0;
            SIZE_T bytesRead = 0;

            if (!ReadProcessMemory(hProcess, (LPCVOID)rootPtrAddr, &rootNodeAddr, sizeof(uintptr_t), &bytesRead)
                || bytesRead != sizeof(uintptr_t)) {
                fprintf(stderr, "Hata: root pointer okunamadi (Kod: %lu)\n", (unsigned long)GetLastError());
                printf("ERR\n");
                continue;
            }

            printTreeJson(hProcess, rootNodeAddr, 0);
            printf("\n"); 
        } else if (strcmp(cmd, "QUIT") == 0) {
            printf("BYE\n");
            break;
        } else {
            printf("ERR\n");
        }
    }

    CloseHandle(hProcess);

    return 0;
}
