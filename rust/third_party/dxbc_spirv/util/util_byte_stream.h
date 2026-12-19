#pragma once

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <type_traits>
#include <vector>

#include "util_fourcc.h"

namespace dxbc_spv::util {

                                                    
template<size_t S> struct uint_type;
template<> struct uint_type<1u> { using type = uint8_t; };
template<> struct uint_type<2u> { using type = uint16_t; };
template<> struct uint_type<4u> { using type = uint32_t; };
template<> struct uint_type<8u> { using type = uint64_t; };

template<typename T> using uint_type_t = typename uint_type<sizeof(T)>::type;


                                                                 
class ByteReader {

public:

  ByteReader() = default;
  ByteReader(const void* data, size_t size)
  : m_data(reinterpret_cast<const unsigned char*>(data))
  , m_size(size), m_offset(0u), m_eof(!m_data) { }

                                                       
  const void* getData(size_t offset) const {
    return &m_data[offset];
  }

                                             
  size_t getSize() const {
    return m_size;
  }

                                         
  size_t getRemaining() const {
                                                         
                                                
    return m_size - m_offset;
  }

                                    
  size_t getOffset() const {
    return m_offset;
  }

                                              
                                                
  ByteReader getRange(size_t offset, size_t size) const {
    if (offset > m_size || size > m_size - offset)
      return ByteReader(nullptr, 0u);

    return ByteReader(&m_data[offset], size);
  }

                                                      
  ByteReader getRangeRelative(size_t offset, size_t size) const {
    return getRange(m_offset + offset, size);
  }

                                   
  void moveTo(size_t n) {
    m_offset = std::min(n, m_size);
  }

                                                    
                                                           
  bool skip(size_t n) {
    if (n > m_size - m_offset) {
      m_eof = true;
      return false;
    }

    m_offset += n;
    return true;
  }

                                                                  
  template<typename T, std::enable_if_t<std::is_arithmetic_v<T>, bool> = true>
  bool read(T& dst) {
    if (sizeof(dst) > getRemaining()) {
      m_eof = true;
      return false;
    }

    uint_type_t<T> value;
    readUint(&m_data[m_offset], value);

    std::memcpy(&dst, &value, sizeof(dst));

    m_offset += sizeof(dst);
    return true;
  }

                         
  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  bool read(T& dst) {
    std::underlying_type_t<T> data = 0;

    if (!read(data))
      return false;

    dst = T(data);
    return true;
  }

                                             
  template<typename T, std::enable_if_t<(std::is_trivially_copyable_v<T> && sizeof(T) == 1u), bool> = true>
  bool read(size_t n, T* dst) {
    if (n > getRemaining()) {
      m_eof = true;
      return false;
    }

    std::memcpy(dst, &m_data[m_offset], n);

    m_offset += n;
    return true;
  }

                                  
  bool read(FourCC& cc) {
    return read(cc.c.size(), cc.c.data());
  }

                                                    
  template<typename T>
  bool readString(T& container) {
    char ch = '\0';

    while (read(ch) && ch)
      container.push_back(ch);

    return operator bool ();
  }

                                                 
  explicit operator bool () const {
    return !m_eof;
  }

private:

  const unsigned char*  m_data    = nullptr;
  size_t                m_size    = 0u;
  size_t                m_offset  = 0u;
  bool                  m_eof     = true;

                                                                  
                                                   
  static void readUint(const unsigned char* data, uint8_t& dst) {
    dst = data[0u];
  }

  static void readUint(const unsigned char* data, uint16_t& dst) {
    dst = uint16_t(data[0u]) | (uint16_t(data[1u]) << 8);
  }

  static void readUint(const unsigned char* data, uint32_t& dst) {
    dst = (uint32_t(data[0u]) <<  0) | (uint32_t(data[1u]) <<  8) |
          (uint32_t(data[2u]) << 16) | (uint32_t(data[3u]) << 24);
  }

  static void readUint(const unsigned char* data, uint64_t& dst) {
    dst = (uint64_t(data[0u]) <<  0) | (uint64_t(data[1u]) <<  8) |
          (uint64_t(data[2u]) << 16) | (uint64_t(data[3u]) << 24) |
          (uint64_t(data[4u]) << 32) | (uint64_t(data[5u]) << 40) |
          (uint64_t(data[6u]) << 48) | (uint64_t(data[7u]) << 56);
  }

};


                                                          
class ByteWriter {

public:

  ByteWriter() = default;

  ByteWriter(std::vector<unsigned char>&& container)
  : m_data(std::move(container)) { }

                                               
  size_t getSize() const {
    return m_data.size();
  }

                                        
  size_t getCursor() const {
    return m_offset;
  }

                                                              
                                                 
  void moveTo(size_t n) {
    m_offset = n;
  }

                                                          
                         
  size_t moveToEnd() {
    m_offset = getSize();
    return m_offset;
  }

                                                           
                                                             
                           
  bool reserve(size_t n) {
    if (n && m_offset > m_data.size())
      return false;

    if (m_offset + n > getSize())
      m_data.resize(m_offset + n);
    return true;
  }

                                              
  template<typename T, std::enable_if_t<std::is_arithmetic_v<T>, bool> = true>
  bool write(T data) {
    if (!reserve(sizeof(data)))
      return false;

    uint_type_t<T> value;
    std::memcpy(&value, &data, sizeof(value));

    writeUint(&m_data[m_offset], value);

    m_offset += sizeof(data);
    return true;
  }

                              
  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  bool write(T data) {
    return write(std::underlying_type_t<T>(data));
  }

                                    
  template<typename T, std::enable_if_t<(std::is_trivially_copyable_v<T> && sizeof(T) == 1u), bool> = true>
  bool write(size_t size, const T* data) {
    if (!reserve(size))
      return false;

    std::memcpy(&m_data[m_offset], data, size);

    m_offset += size;
    return true;
  }

                                   
  bool write(const FourCC& cc) {
    return write(cc.c.size(), cc.c.data());
  }

                                      
  bool write(const char* str) {
    return write(std::strlen(str) + 1u, str);
  }

                                                          
                                                         
  std::vector<unsigned char> extract() && {
    m_eof = m_eof || !m_data.empty();
    return std::move(m_data);
  }

                                                          
                                                           
                                         
  explicit operator bool () const {
    return !m_eof;
  }

private:

  std::vector<unsigned char> m_data;
  size_t                     m_offset = 0u;
  bool                       m_eof = false;

  static void writeUint(unsigned char* data, uint8_t value) {
    data[0u] = value;
  }

  static void writeUint(unsigned char* data, uint16_t value) {
    data[0u] = uint8_t(value);
    data[1u] = uint8_t(value >> 8u);
  }

  static void writeUint(unsigned char* data, uint32_t value) {
    data[0u] = uint8_t(value);
    data[1u] = uint8_t(value >> 8u);
    data[2u] = uint8_t(value >> 16u);
    data[3u] = uint8_t(value >> 24u);
  }

  static void writeUint(unsigned char* data, uint64_t value) {
    data[0u] = uint8_t(value);
    data[1u] = uint8_t(value >> 8u);
    data[2u] = uint8_t(value >> 16u);
    data[3u] = uint8_t(value >> 24u);
    data[4u] = uint8_t(value >> 32u);
    data[5u] = uint8_t(value >> 40u);
    data[6u] = uint8_t(value >> 48u);
    data[7u] = uint8_t(value >> 56u);
  }

};

}
