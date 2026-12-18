#include "CNeonSupport.h"
#include <CommonCrypto/CommonKeyDerivation.h>
#include <stdlib.h>
#include <string.h>
#include <zlib.h>

int neon_pbkdf2(const uint8_t *password, size_t password_length, const uint8_t *salt, size_t salt_length, uint8_t *key) {
    return CCKeyDerivationPBKDF(kCCPBKDF2, (const char *)password, password_length, salt, salt_length, kCCPRFHmacAlgSHA256, 65536, key, 32);
}
int neon_gzip(const uint8_t *input, size_t length, uint8_t **output, size_t *output_length, int decompress) {
    if (length > UINT32_MAX) return Z_MEM_ERROR;
    z_stream stream = {0};
    int status = decompress ? inflateInit2(&stream, 15 + 16) : deflateInit2(&stream, Z_DEFAULT_COMPRESSION, Z_DEFLATED, 15 + 16, 8, Z_DEFAULT_STRATEGY);
    if (status != Z_OK) return status;
    stream.next_in = (Bytef *)input;
    stream.avail_in = (uInt)length;
    size_t capacity = 16384, used = 0;
    uint8_t *buffer = malloc(capacity);
    if (!buffer) { if (decompress) inflateEnd(&stream); else deflateEnd(&stream); return Z_MEM_ERROR; }
    do {
        if (used == capacity) {
            if (capacity >= 16 * 1024 * 1024) { status = Z_MEM_ERROR; break; }
            capacity *= 2;
            uint8_t *grown = realloc(buffer, capacity);
            if (!grown) { status = Z_MEM_ERROR; break; }
            buffer = grown;
        }
        stream.next_out = buffer + used;
        stream.avail_out = (uInt)(capacity - used);
        status = decompress ? inflate(&stream, Z_NO_FLUSH) : deflate(&stream, Z_FINISH);
        used = (size_t)stream.total_out;
        if (status != Z_OK && status != Z_STREAM_END && status != Z_BUF_ERROR) break;
        if (status == Z_BUF_ERROR && stream.avail_out > 0) break;
    } while (status != Z_STREAM_END);
    if (decompress) inflateEnd(&stream); else deflateEnd(&stream);
    if (status != Z_STREAM_END) { free(buffer); return status; }
    *output = buffer; *output_length = used;
    return Z_OK;
}
void neon_free(void *pointer) { free(pointer); }
