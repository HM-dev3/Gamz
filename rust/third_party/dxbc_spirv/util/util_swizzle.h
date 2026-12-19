#pragma once

#include <cstddef>
#include <cstdint>
#include <iostream>

#include "util_bit.h"
#include "util_debug.h"
#include "util_flags.h"

namespace dxbc_spv::util {

                                               
enum class ComponentBit : uint8_t {
  eX = (1u << 0),
  eY = (1u << 1),
  eZ = (1u << 2),
  eW = (1u << 3),

  eAll = 0xfu,

  eFlagEnum = 0u
};

using WriteMask = util::Flags<ComponentBit>;


                                                                
                                                                
                                                            
WriteMask extractConsecutiveComponents(WriteMask mask);


                                                           
inline WriteMask makeWriteMaskForComponents(uint32_t n) {
  dxbc_spv_assert(n <= 4u);
  return WriteMask(uint8_t((1u << n) - 1u));
}


                                                
enum class Component : uint8_t {
  eX = 0u,
  eY = 1u,
  eZ = 2u,
  eW = 3u,
};


                                                                   
inline ComponentBit componentBit(Component which) {
  return ComponentBit(1u << uint8_t(which));
}


                                                                   
inline Component componentFromBit(ComponentBit bit) {
  return Component(util::tzcnt(uint32_t(bit)));
}


                     
class Swizzle {

public:

  Swizzle() = default;

                                                      
  explicit Swizzle(uint8_t raw)
  : m_raw(raw) { }

                                                     
  Swizzle(Component x, Component y, Component z, Component w)
  : m_raw(uint8_t(x) | (uint8_t(y) << 2u) | (uint8_t(z) << 4u) | (uint8_t(w) << 6u)) { }

                                                   
  explicit Swizzle(Component c)
  : Swizzle(c, c, c, c) { }

                                    
  Component x() const { return Component(util::bextract(m_raw, 0u, 2u)); }
  Component y() const { return Component(util::bextract(m_raw, 2u, 2u)); }
  Component z() const { return Component(util::bextract(m_raw, 4u, 2u)); }
  Component w() const { return Component(util::bextract(m_raw, 6u, 2u)); }

                                                                 
  Component get(uint32_t index) const {
    return Component(util::bextract(m_raw, 2u * index, 2u));
  }

                                                            
  Component map(Component which) const {
    return get(uint8_t(which));
  }

                                                         
  Component map(ComponentBit which) const {
    return map(componentFromBit(which));
  }

                                                                             
                                                                                
                                                                                
                                                                                
  WriteMask getReadMask(WriteMask accessMask) const;

                                                                                
                                                                                
                                                                       
  Swizzle compact(WriteMask accessMask) const;

                                                                    
  bool contains(Component which, WriteMask accessMask) const {
    return bool(getReadMask(accessMask) & componentBit(which));
  }

                                    
  explicit operator uint8_t () const {
    return m_raw;
  }

                              
  bool operator == (const Swizzle& other) const { return m_raw == other.m_raw; }
  bool operator != (const Swizzle& other) const { return m_raw != other.m_raw; }

                                 
  static Swizzle identity() {
    return Swizzle(Component::eX, Component::eY, Component::eZ, Component::eW);
  }

private:

  uint8_t m_raw = 0u;

};

std::ostream& operator << (std::ostream& os, Component component);
std::ostream& operator << (std::ostream& os, ComponentBit component);
std::ostream& operator << (std::ostream& os, WriteMask mask);
std::ostream& operator << (std::ostream& os, Swizzle swizzle);

}
