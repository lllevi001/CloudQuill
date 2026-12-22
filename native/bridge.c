#include <jni.h>
#include <stdlib.h>
#include <string.h>
extern char* YunCall(char*,int);
JNIEXPORT jbyteArray JNICALL Java_cn_yunjian_notes_Cloud_invoke(JNIEnv *e, jclass c, jbyteArray input) {
    jsize n=(*e)->GetArrayLength(e,input);
    jbyte *b=(*e)->GetByteArrayElements(e,input,NULL);
    if (!b) return NULL;
    char *out=YunCall((char*)b,(int)n);
    memset(b,0,n);
    (*e)->ReleaseByteArrayElements(e,input,b,JNI_ABORT);
    if (!out) return NULL;
    size_t len=strlen(out);
    jbyteArray result=(*e)->NewByteArray(e,len);
    if(result) (*e)->SetByteArrayRegion(e,result,0,len,(const jbyte*)out);
    memset(out,0,len);free(out);
    return result;
}
