#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <inttypes.h>
#include <stdio.h>

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>

typedef struct TreeNode{
    int16_t data;
    uintptr_t *left;
    uintptr_t *right;
}TreeNode;

int main(int argc, char *argv[]){
    setvbuf(stdout, NULL, _IONBF, 0);

    if(argc < 3){
        fprintf(stderr, "Kullanim: %s <pid> <root_ptr_hex>/n", argv[0]);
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
    unsigned long long addrVal = strtoul(argv[2], &endAddr, 0);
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

    printf("Baglanti basarili! PID: %lu | &root: 0x%llx\n",
           (unsigned long)pid,
           (unsigned long long)rootPtrAddr);

    



    CloseHandle(hProcess);

    return 0;
}
