#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <stdbool.h>
#include <limits.h>
#include <inttypes.h>

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>

typedef struct TreeNode {
    int64_t data;
    struct TreeNode *left;
    struct TreeNode *right;
} TreeNode;

TreeNode* insert(TreeNode*, int64_t);
TreeNode* init(int64_t data);
bool search(TreeNode*, int64_t);
void inOrder(TreeNode*);
void preOrder(TreeNode* root);
void postOrder(TreeNode* root);
int64_t findMax(TreeNode*);
int64_t findMin(TreeNode*);
TreeNode* delete(TreeNode* root, int64_t data);
void freeTree(TreeNode **root);

TreeNode* insert(TreeNode* root, int64_t data){
    if(root == NULL){
        return init(data);
    }
    if(data > root->data){
        root->right = insert(root->right, data);
    }
    else if(data < root->data){
        root->left = insert(root->left, data);
    }

    return root;
}

bool search(TreeNode* root, int64_t aranan){
    if(root == NULL){
        return false;
    }

    if(aranan == root->data){
        return true;
    }

    if(aranan > root->data){
        return search(root->right, aranan);
    }
    else{
        return search(root->left, aranan);
    }
}

void inOrder(TreeNode* root){
    if(root == NULL){
        return;
    }
    
    inOrder(root->left);
    printf("%" PRId64 "\n", root->data);
    inOrder(root->right);
}

void postOrder(TreeNode* root){
    if(root == NULL){
        return;
    }

    postOrder(root->left);
    postOrder(root->right);
    printf("%" PRId64 "\n", root->data);
}

void preOrder(TreeNode* root){
    if(root == NULL){
        return;
    }
    
    printf("%" PRId64 "\n", root->data);
    preOrder(root->left);
    preOrder(root->right);
}

int64_t findMax(TreeNode* root){
    if(root == NULL){
        return INT64_MIN;
    }
    int64_t maxVal = root->data;
    while (root != NULL){
        maxVal = root->data;
        root = root->right;
    }
    return maxVal;
}

int64_t findMin(TreeNode* root){
    if(root == NULL){
        return INT64_MAX;
    }
    int64_t minVal = root->data;
    while (root != NULL){
        minVal = root->data;
        root = root->left;
    }
    return minVal;
}

TreeNode* init(int64_t data){
    TreeNode *temp = (TreeNode*)malloc(sizeof(TreeNode));
    if(temp == NULL){
        fprintf(stderr, "Bellek ayrilamadi\n");
    }
    else{
        temp->data = data;
        temp->left = NULL;
        temp->right = NULL;
    }
    return temp;
}

TreeNode* delete(TreeNode* root, int64_t data){
    if(root == NULL){
        return NULL;
    }

    if(data < root->data){
        root->left = delete(root->left, data);
    }
    else if(data > root->data){
        root->right = delete(root->right, data);
    }
    else{
        if(root->right == NULL && root->left == NULL){
            free(root);
            return NULL;
        }
        else if(root->left == NULL){
            TreeNode *temp = root->right;
            free(root);
            return temp;
        }
        else if (root->right == NULL){
            TreeNode *temp = root->left;
            free(root);
            return temp;
        }
        else{
            int64_t sagMin = findMin(root->right);
            root->data = sagMin;
            root->right = delete(root->right, sagMin);
        }
    }
    return root;
}

void freeTree(TreeNode **root){
    if(root == NULL || *root == NULL){
        return;
    }

    freeTree(&((*root)->left));
    freeTree(&((*root)->right));
    
    free(*root);
    *root = NULL;
}

int main(void) {
    setvbuf(stdout, NULL, _IONBF, 0);

    TreeNode *root = NULL;
    printf("READY %lu 0x%llx\n",
           (unsigned long)GetCurrentProcessId(),
           (unsigned long long)(uintptr_t)&root);

    char line[128];
    while (fgets(line, sizeof(line), stdin) != NULL) {
        char cmd[16];
        long long val = 0;
        int parsed = sscanf(line, "%15s %lld", cmd, &val);
        if (parsed <= 0) {
            continue;
        }

        if (strcmp(cmd, "ADD") == 0 && parsed == 2) {
            root = insert(root, (int64_t)val);
            printf("OK\n");
        } else if (strcmp(cmd, "DEL") == 0 && parsed == 2) {
            root = delete(root, (int64_t)val);
            printf("OK\n");
        } else if (strcmp(cmd, "QUIT") == 0) {
            freeTree(&root);
            printf("BYE\n");
            break;
        } else {
            printf("ERR\n");
        }
    }

    freeTree(&root);
    return 0;
}