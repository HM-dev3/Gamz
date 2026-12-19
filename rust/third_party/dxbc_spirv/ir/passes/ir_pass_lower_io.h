#pragma once

#include <array>
#include <optional>

#include "../ir.h"
#include "../ir_builder.h"

#include "../../util/util_hash.h"
#include "../../util/util_swizzle.h"

namespace dxbc_spv::ir {

                        
enum class IoEntryType : uint8_t {
  ePerVertex  = 0u,
  ePerPatch   = 1u,
  eBuiltIn    = 2u,
};


                            
class IoLocation {
  static constexpr uint8_t TypeMask   = 0xc0u;
  static constexpr uint8_t TypeShift  = 6u;
  static constexpr uint8_t InfoMask   = (1u << TypeShift) - 1u;
public:

  IoLocation() = default;

                                                         
  explicit IoLocation(BuiltIn builtIn, uint8_t mask)
  : m_info(encodeBuiltIn(builtIn))
  , m_mask(mask) { }

                                                              
  explicit IoLocation(IoEntryType type, uint8_t location, uint8_t mask)
  : m_info(encodeLocation(type, location))
  , m_mask(mask) { }

                                       
  IoEntryType getType() const {
    return IoEntryType(m_info >> TypeShift);
  }

                                                          
                                      
  BuiltIn getBuiltIn() const {
    return BuiltIn(m_info & InfoMask);
  }

                                                                     
                                                            
  uint8_t getLocationIndex() const {
    return m_info & InfoMask;
  }

                                                               
                                                                 
                                                                
  uint8_t getComponentMask() const {
    return m_mask;
  }

                                           
  uint8_t getFirstComponentBit() const {
    return m_mask & -m_mask;
  }

                                           
  uint8_t getFirstComponentIndex() const {
    return util::tzcnt(getFirstComponentBit());
  }

                                       
  uint8_t computeComponentCount() const {
    return util::popcnt(m_mask);
  }

                                                                                
                                                                                  
                                                                              
                                                  
  bool isOrderedBefore(const IoLocation& other) const {
    uint16_t aBits = (uint16_t(this->m_info) << 8u) | uint16_t(this->getFirstComponentBit());
    uint16_t bBits = (uint16_t(other.m_info) << 8u) | uint16_t(other.getFirstComponentBit());

    return aBits < bBits;
  }

                                                       
  bool overlaps(const IoLocation& other) const {
    if (getType() != other.getType())
      return false;

    bool sameLocation = (getType() == IoEntryType::eBuiltIn)
      ? getBuiltIn() == other.getBuiltIn()
      : getLocationIndex() == other.getLocationIndex();

    return sameLocation && (getComponentMask() & other.getComponentMask());
  }

                                                            
  bool covers(const IoLocation& other) const {
    if (getType() != other.getType())
      return false;

    bool sameLocation = (getType() == IoEntryType::eBuiltIn)
      ? getBuiltIn() == other.getBuiltIn()
      : getLocationIndex() == other.getLocationIndex();

    return sameLocation && !(~getComponentMask() & other.getComponentMask());
  }

                            
  bool operator == (const IoLocation& other) const { return m_info == other.m_info && m_mask == other.m_mask; }
  bool operator != (const IoLocation& other) const { return m_info != other.m_info || m_mask != other.m_mask; }

private:

  uint8_t m_info = 0u;
  uint8_t m_mask = 0u;

  static uint8_t encodeLocation(IoEntryType type, uint8_t location) {
    return (uint8_t(type) << TypeShift) | location;
  }

  static uint8_t encodeBuiltIn(BuiltIn b) {
    return encodeLocation(IoEntryType::eBuiltIn, uint32_t(b));
  }

};


                    
struct IoSemantic {
  std::string name  = { };
  uint32_t    index = 0u;

  bool matches(const IoSemantic& other) const {
    return util::compareCaseInsensitive(name.c_str(), other.name.c_str()) && index == other.index;
  }

  explicit operator bool () const {
    return !name.empty();
  }
};


                                                                          
                                                                     
class IoMap {

public:

  IoMap();

  ~IoMap();

                                         
  void add(IoLocation entry, IoSemantic semantic);

                                                          
                                                             
  IoSemantic getSemanticForEntry(IoLocation entry) const;

                                                  
  std::optional<IoLocation> getLocationForSemantic(const IoSemantic& semantic) const;

                          
  uint32_t getCount() const {
    return uint32_t(m_entries.size());
  }

                      
  const IoLocation& get(uint32_t index) const {
    return m_entries.at(index);
  }

                                       
  auto begin() const { return m_entries.cbegin(); }
  auto end() const { return m_entries.end(); }

                                                
  static IoMap forInputs(const Builder& builder);

                                                                          
                                                                  
  static IoMap forOutputs(const Builder& builder, uint32_t stream);

                                                                 
                                                                
  static bool checkCompatibility(ShaderStage prevStage, const IoMap& prevStageOut,
          ShaderStage stage, const IoMap& stageIn, bool matchSemantics);

                                                       
  static bool builtInIsGenerated(BuiltIn builtIn, ShaderStage prevStage, ShaderStage stage);

                                                  
  static ShaderStage getStageForBuilder(const Builder& builder);

                             
  static IoLocation getEntryForOp(ShaderStage stage, const Op& op);

                                                  
  static IoSemantic getSemanticForOp(const Builder& builder, const Op& op);

private:

  struct IoSemanticEntry {
    IoLocation location = { };
    uint16_t index = 0u;
    std::string name = { };
  };

                                      
  static IoLocation getEntryForBuiltIn(const Op& op);

                                     
  static IoLocation getEntryForLocation(ShaderStage stage, const Op& op);

  util::small_vector<IoLocation, 32> m_entries;

  util::small_vector<IoSemanticEntry, 16> m_semantics;

};


                                                          
struct IoXfbInfo {
  std::string semanticName;
  uint8_t     semanticIndex = 0u;
  uint8_t     componentMask = 0u;
  uint8_t     stream = 0u;
  uint8_t     buffer = 0u;
  uint16_t    offset = 0u;
  uint16_t    stride = 0u;

  bool operator == (const IoXfbInfo& other) const {
    return semanticName == other.semanticName
        && semanticIndex == other.semanticIndex
        && componentMask == other.componentMask
        && stream == other.stream
        && buffer == other.buffer
        && offset == other.offset
        && stride == other.stride;
  }

  bool operator != (const IoXfbInfo& other) const {
    return !operator == (other);
  }
};


                        
enum class IoSemanticType : uint32_t {
  eInput  = 0u,
  eOutput = 1u,
};


                                                  
enum class IoOutputComponent : uint8_t {
  eX    = 0u,
  eY    = 1u,
  eZ    = 2u,
  eW    = 3u,
  eOne  = 4u,
  eZero = 5u,
};

                               
struct IoOutputSwizzle {
  IoOutputComponent x = IoOutputComponent::eX;
  IoOutputComponent y = IoOutputComponent::eY;
  IoOutputComponent z = IoOutputComponent::eZ;
  IoOutputComponent w = IoOutputComponent::eW;
};


                                                                    
  
                                                                         
                                                                          
                                                                                  
class LowerIoPass {
  static constexpr uint32_t IoLocationCount = 32u;
public:

  LowerIoPass(Builder& builder);

  ~LowerIoPass();

                                                                     
  std::optional<IoLocation> getSemanticInfo(const char* name, uint32_t index, IoSemanticType type, uint32_t stream) const;

                                                                               
                                                                      
  bool changeGsInputPrimitiveType(PrimitiveType primitiveType);

                                                                                 
                                                                                
                                            
  bool resolveUnusedOutputs(const IoMap& consumedOutputs);

                                                                              
                                                                               
                                                                                
  bool resolveXfbOutputs(size_t entryCount, const IoXfbInfo* entries, int32_t rasterizedStream);

                                                                                   
                                                                     
  bool resolvePatchConstantLocations(const IoMap& hullOutput);

                                                                                  
                                    
  bool resolveSemanticIo(const IoMap& prevStageOut);

                                                                                    
                                                                                     
                                                                                   
                                                                                      
  bool resolveMismatchedIo(ShaderStage prevStage, const IoMap& prevStageOut);

                                                                                  
                                                                              
                                                                     
  void resolveUnwrittenPsOutputs();

                                                                              
                                                                  
  bool demoteMultisampledSrv();

                                                                         
                                                                      
  void enableFlatInterpolation(uint32_t locationMask);

                                                                                    
                                                                                  
  void enableSampleInterpolation();

                                                                                       
                                                                                     
                                                                  
  bool swizzleOutputs(uint32_t outputCount, const IoOutputSwizzle* swizzles);

                                                                                   
                                                     
  void lowerSampleCountToSpecConstant(uint32_t specId);

                                                                              
                                                                               
             
  void lowerLegacyBuiltInToCbv(ir::BuiltIn builtIn, uint32_t regSpace, uint32_t regIndex);

                                                                               
                                                                               
                                                                        
  SsaDef lowerSpecConstantsToCbv(uint32_t regSpace, uint32_t regIndex);

private:

  struct OutputInfo {
    ScalarType              scalarType      = ScalarType::eVoid;
    uint8_t                 arraySize       = 0u;
    InterpolationModes      interpolation   = { };
    std::array<uint8_t, 4u> componentCounts = { };
  };

  using OutputComponentMap = std::array<OutputInfo, IoLocationCount>;

  struct XfbComponentInfo {
    uint8_t buffer         = 0u;
    uint8_t componentIndex = 0xffu;
  };

  using XfbComponentMap = std::array<XfbComponentInfo, IoLocationCount>;

  Builder&    m_builder;

  SsaDef      m_entryPoint = { };
  ShaderStage m_stage = { };

  void scalarizeInputLoads();

  void scalarizeInputLoadsForInput(Builder::iterator op);

  Builder::iterator resolveMismatchedBuiltIn(ShaderStage prevStage, const IoMap& prevStageOut, Builder::iterator op);

  void resolveMismatchedLocation(IoEntryType type, uint32_t location, const OutputInfo& outputs);

  void resolveMismatchedIoVar(const Op& oldVar, uint32_t oldComponent, SsaDef newVar, SsaDef newComponent);

  void rewriteBuiltInInputToZero(Builder::iterator op, uint32_t firstComponent);

  bool emitXfbForOutput(size_t entryCount, const IoXfbInfo* entries, Builder::iterator op, XfbComponentMap& map);

  const IoXfbInfo* findXfbEntry(size_t entryCount, const IoXfbInfo* entries, Builder::iterator op);

  std::pair<uint32_t, uint32_t> allocXfbOutput(XfbComponentMap& map, uint32_t buffer);

  Builder::iterator removeOutput(Builder::iterator op);

  void removeUnusedStreams();

  void resolveUnwrittenPsOutput(SsaDef declaration);

  util::WriteMask determineOutputStoreComponentMask(SsaDef declaration);

  bool remapTessIoLocation(Builder::iterator op, uint32_t perPatchMask, uint32_t perVertexMask);

  bool rewriteMultisampledDescriptorUse(SsaDef descriptorDef);

  static uint32_t getStreamForIoVariable(const Op& op);

  static bool builtInIsArray(BuiltIn builtIn);

  static bool inputNeedsComponentIndex(const Op& op);

};

}

namespace std {

template<>
struct hash<dxbc_spv::ir::IoXfbInfo> {
  size_t operator () (const dxbc_spv::ir::IoXfbInfo& xfb) const {
    size_t hash = std::hash<std::string>()(xfb.semanticName);
    hash = dxbc_spv::util::hash_combine(hash, xfb.semanticIndex);
    hash = dxbc_spv::util::hash_combine(hash, xfb.componentMask);
    hash = dxbc_spv::util::hash_combine(hash, xfb.stream);
    hash = dxbc_spv::util::hash_combine(hash, xfb.buffer);
    hash = dxbc_spv::util::hash_combine(hash, xfb.offset);
    hash = dxbc_spv::util::hash_combine(hash, xfb.stride);
    return hash;
  }
};

}
