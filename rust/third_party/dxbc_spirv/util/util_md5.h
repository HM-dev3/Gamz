#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <ostream>

namespace dxbc_spv::util::md5 {

                         
struct Digest {
  std::array<uint8_t, 16u> data = { };

  bool operator == (const Digest& other) const { return !std::memcmp(data.data(), other.data.data(), sizeof(data)); }
  bool operator != (const Digest& other) const { return  std::memcmp(data.data(), other.data.data(), sizeof(data)); }
};


                     
class Hasher {
  constexpr static size_t BlockSize = 64u;
public:

  Hasher() = default;

                               
  void update(const void* data, size_t size);

                                                    
                                                     
  Digest finalize();

                                                     
                         
  Digest getDigest();

                                                       
                                       
  static Digest compute(const void* data, size_t size);

private:

  std::array<uint8_t, BlockSize> m_block = { };
  uint64_t m_size = 0u;

  std::array<uint32_t, 4u> m_state = {
    0x67452301u, 0xefcdab89u,
    0x98badcfeu, 0x10325476u,
  };

  void processBlock(const unsigned char* data);

  void padBlock();

  void reset();

  static uint32_t readDword(const unsigned char* src);

};

                  
std::ostream& operator << (std::ostream& os, const Digest& hash);

}
