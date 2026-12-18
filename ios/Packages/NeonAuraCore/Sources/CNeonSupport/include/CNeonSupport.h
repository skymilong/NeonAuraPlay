#ifndef CNEONSUPPORT_H
#define CNEONSUPPORT_H
#include <stddef.h>
#include <stdint.h>
int neon_pbkdf2(const uint8_t *password, size_t password_length, const uint8_t *salt, size_t salt_length, uint8_t *key);
int neon_gzip(const uint8_t *input, size_t input_length, uint8_t **output, size_t *output_length, int decompress);
void neon_free(void *pointer);
#endif
