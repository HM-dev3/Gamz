#include "util_swizzle.h"

namespace dxbc_spv::util {

WriteMask extractConsecutiveComponents(WriteMask mask) {
  if (!mask)
    return WriteMask();

  auto raw = uint8_t(mask);

                                          
  auto first = raw & -raw;

                                                                       
                                                                   
  auto block = (raw + first);

                                                               
                                                  
  block &= -block;
  block -= 1u;

                                                             
  return WriteMask(block & raw);
}




WriteMask Swizzle::getReadMask(WriteMask accessMask) const {
  WriteMask readMask = 0u;

  for (uint32_t i = 0u; i < 4u; i++) {
    auto component = Component(i);

    if (accessMask & componentBit(component))
      readMask |= componentBit(map(component));
  }

  return readMask;
}


Swizzle Swizzle::compact(WriteMask accessMask) const {
  uint8_t swizzle = 0u;
  uint8_t shift = 0u;

  for (uint32_t i = 0u; i < 4u; i++) {
    auto component = Component(i);

    if (accessMask & componentBit(component)) {
      swizzle |= util::bextract(m_raw, 2u * i, 2u) << shift;
      shift += 2u;
    }
  }

  return Swizzle(swizzle);
}


std::ostream& operator << (std::ostream& os, Component component) {
  switch (component) {
    case Component::eX: return os << 'x';
    case Component::eY: return os << 'y';
    case Component::eZ: return os << 'z';
    case Component::eW: return os << 'w';
  }

  return os << "Component(" << uint32_t(uint8_t(component)) << ")";
}

std::ostream& operator << (std::ostream& os, ComponentBit component) {
  switch (component) {
    case ComponentBit::eX: return os << 'x';
    case ComponentBit::eY: return os << 'y';
    case ComponentBit::eZ: return os << 'z';
    case ComponentBit::eW: return os << 'w';

    case ComponentBit::eAll:
    case ComponentBit::eFlagEnum: break;
  }

  return os << "ComponentBit(" << uint32_t(uint8_t(component)) << ")";
}

std::ostream& operator << (std::ostream& os, WriteMask mask) {
  for (uint32_t i = 0u; i < 4u; i++) {
    if (mask & componentBit(Component(i)))
      os << Component(i);
  }

  return os;
}

std::ostream& operator << (std::ostream& os, Swizzle swizzle) {
  for (uint32_t i = 0u; i < 4u; i++)
    os << swizzle.get(i);

  return os;
}

}
