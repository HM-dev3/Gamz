#pragma once

#include <array>
#include <iostream>
#include <type_traits>

#include "dxbc_types.h"

#include "../util/util_byte_stream.h"
#include "../util/util_debug.h"
#include "../util/util_small_vector.h"

namespace dxbc_spv::dxbc {

class Instruction;

                                                
                                           
constexpr uint32_t ExtendedTokenBit = 1u << 31;


                   
enum class ShaderType : uint32_t {
  ePixel    = 0u,
  eVertex   = 1u,
  eGeometry = 2u,
  eHull     = 3u,
  eDomain   = 4u,
  eCompute  = 5u,
};


                                                            
                                                          
inline ir::ShaderStage resolveShaderStage(ShaderType type) {
  return ir::ShaderStage(1u << uint32_t(type));
}


                         
class ShaderInfo {

public:

  constexpr static uint32_t DwordCount = 2u;

  ShaderInfo() = default;

                                                                    
                                                              
  ShaderInfo(ShaderType type, uint32_t major, uint32_t minor, uint32_t dwordCount)
  : m_versionToken((uint32_t(type) << 16) | ((major & 0xfu) << 4u) | (minor & 0xfu))
  , m_lengthToken (dwordCount) { }

                           
  explicit ShaderInfo(util::ByteReader& reader);

                                                
  ShaderType getType() const {
    return ShaderType(util::bextract(m_versionToken, 16u, 16u));
  }

                                                         
  std::pair<uint32_t, uint32_t> getVersion() const {
    return std::make_pair(
      util::bextract(m_versionToken, 4u, 4u),
      util::bextract(m_versionToken, 0u, 4u));
  }

                                                                    
                                             
  uint32_t getDwordCount() const {
    return m_lengthToken;
  }

                                                                   
  void setDwordCount(uint32_t n) {
    m_lengthToken = n;
  }

                                           
  bool write(util::ByteWriter& writer) const;

                                            
  explicit operator bool () const {
    return m_lengthToken >= DwordCount;
  }

private:

  uint32_t m_versionToken = 0u;
  uint32_t m_lengthToken  = 0u;

  void resetOnError();

};


                           
enum class ExtendedOpcodeType : uint32_t {
  eNone               = 0u,
  eSampleControls     = 1u,
  eResourceDim        = 2u,
  eResourceReturnType = 3u,
};

inline uint32_t makeExtendedOpcode(ExtendedOpcodeType type, uint32_t payload) {
  return uint32_t(type) | (payload << 6u);
}

inline ExtendedOpcodeType extractExtendedOpcodeType(uint32_t token) {
  return ExtendedOpcodeType(util::bextract(token, 0u, 6u));
}

inline uint32_t extractExtendedOpcodePayload(uint32_t token) {
                             
  return util::bextract(token, 6u, 25u);
}


                       
enum class CustomDataType : uint32_t {
  eComment            = 0u,
  eDebugInfo          = 1u,
  eOpaque             = 2u,
  eDclIcb             = 3u,
  eShaderMessage      = 4u,
  eShaderClipPlaneMap = 5u,
};


                           
class SampleControlToken {

public:

  SampleControlToken() = default;

                                                           
  explicit SampleControlToken(uint32_t token)
  : m_token(token) { }

                                                                
  SampleControlToken(int32_t u, int32_t v, int32_t w)
  : m_token((util::bextract(uint32_t(u), 0u, 4u) <<  3u) |
            (util::bextract(uint32_t(v), 0u, 4u) <<  7u) |
            (util::bextract(uint32_t(w), 0u, 4u) << 11u)) { }

                                                           
  int32_t u() const { return signExtend(util::bextract(m_token,  3u, 4u)); }
  int32_t v() const { return signExtend(util::bextract(m_token,  7u, 4u)); }
  int32_t w() const { return signExtend(util::bextract(m_token, 11u, 4u)); }

                                                    
  uint32_t asToken() const {
    return makeExtendedOpcode(ExtendedOpcodeType::eSampleControls, m_token);
  }

                                           
  bool operator == (const SampleControlToken& other) const { return m_token == other.m_token; }
  bool operator != (const SampleControlToken& other) const { return m_token != other.m_token; }

                                                       
  explicit operator bool () const {
    return util::bextract(m_token, 3u, 12u) != 0u;
  }

private:

  uint32_t m_token = 0u;

  static int32_t signExtend(uint32_t bits) {
    return int32_t(bits | -(bits & 0x8u));
  }

};


                             
  
                                                             
class ResourceDimToken {

public:

  ResourceDimToken() = default;

                                                               
  explicit ResourceDimToken(uint32_t token)
  : m_token(token) { }

                                                                        
  ResourceDimToken(ResourceDim dim, uint32_t structureStride)
  : m_token(uint32_t(dim)) {
    if (dim == ResourceDim::eStructuredBuffer)
      m_token |= structureStride << 5u;
  }

                                    
  ResourceDim getDim() const {
    return ResourceDim(util::bextract(m_token, 0u, 5u));
  }

                                                       
                                                 
  uint32_t getStructureStride() const {
    return util::bextract(m_token, 5u, 12u);
  }

                                                    
  uint32_t asToken() const {
    return makeExtendedOpcode(ExtendedOpcodeType::eResourceDim, m_token);
  }

                                               
  bool operator == (const ResourceDimToken& other) const { return m_token == other.m_token; }
  bool operator != (const ResourceDimToken& other) const { return m_token != other.m_token; }

                                                         
  explicit operator bool() const {
    return m_token != 0u;
  }

private:

  uint32_t m_token = 0u;

};


                               
  
                                                                
                                                               
                                                               
class ResourceTypeToken {

public:

  ResourceTypeToken() = default;

                                                          
  explicit ResourceTypeToken(uint32_t token)
  : m_token(token) { }

                                                            
  ResourceTypeToken(SampledType x, SampledType y, SampledType z, SampledType w)
  : m_token((uint32_t(x) << 0u) | (uint32_t(y) <<  4u) |
            (uint32_t(z) << 8u) | (uint32_t(w) << 12u)) { }

                                                    
  SampledType x() const { return SampledType(util::bextract(m_token,  0u, 4u)); }
  SampledType y() const { return SampledType(util::bextract(m_token,  4u, 4u)); }
  SampledType z() const { return SampledType(util::bextract(m_token,  8u, 4u)); }
  SampledType w() const { return SampledType(util::bextract(m_token, 12u, 4u)); }

                                                    
  uint32_t asToken() const {
    return makeExtendedOpcode(ExtendedOpcodeType::eResourceReturnType, m_token);
  }

                                                           
  uint32_t asImmediate() const {
    return m_token;
  }

                                          
  bool operator == (const ResourceTypeToken& other) const { return m_token == other.m_token; }
  bool operator != (const ResourceTypeToken& other) const { return m_token != other.m_token; }

                                                         
  explicit operator bool() const {
    return m_token != 0u;
  }

private:

  uint32_t m_token = 0u;

};


                                            
  
                                                                       
                                                                    
                     
  
                                                                    
                                                                     
                                   
class OpToken {

public:

  OpToken() = default;

                                                                
                                                                
  explicit OpToken(OpCode opCode)
  : m_token(uint32_t(opCode)) { }

                                                                  
                                                                
                      
  explicit OpToken(uint32_t token)
  : m_token(token) { }

                                            
  explicit OpToken(util::ByteReader& reader);


                                   
  OpCode getOpCode() const {
    return OpCode(util::bextract(m_token, 0u, 11u));
  }


                                                                  
                                                                
                                                            
  bool isCustomData() const {
    return getOpCode() == OpCode::eCustomData;
  }


                                                                  
  CustomDataType getCustomDataType() const {
    return isCustomData()
      ? CustomDataType(util::bextract(m_token, 11u, 21u))
      : CustomDataType();
  }

  OpToken& setCustomDataType(CustomDataType type) {
    if (isCustomData())
      m_token = util::binsert(m_token, uint32_t(type), 11u, 21u);

    return *this;
  }


                                                          
                                                           
  uint32_t getLength() const {
    return isCustomData() ? m_length : util::bextract(m_token, 24u, 7u);
  }

  OpToken& setLength(uint32_t n) {
    if (isCustomData())
      m_length = n;
    else
      m_token = util::binsert(m_token, n, 24u, 7u);

    return *this;
  }


                                                         
  bool isSaturated() const {
    return util::bextract(m_token, 13u, 1u) != 0u;
  }

  OpToken& setSaturated(bool enable) {
    m_token = util::binsert(m_token, uint32_t(enable), 13u, 1u);
    return *this;
  }


                                                              
                                          
  TestBoolean getZeroTest() const {
    return TestBoolean(util::bextract(m_token, 18u, 1u));
  }

  OpToken& setZeroTest(TestBoolean test) {
    m_token = util::binsert(m_token, uint32_t(test), 18u, 1u);
    return *this;
  }


                                                                
                                                                 
  WriteMask getPreciseMask() const {
    return WriteMask(util::bextract(m_token, 19u, 4u));
  }

  OpToken& setPreciseMask(WriteMask mask) {
    m_token = util::binsert(m_token, uint32_t(uint8_t(mask)), 19u, 4u);
    return *this;
  }


                                                 
                                                     
  ReturnType getReturnType() const {
    return ReturnType(util::bextract(m_token, 11u, 1u));
  }

  OpToken& setReturnType(ReturnType type) {
    m_token = util::binsert(m_token, uint32_t(type), 11u, 1u);
    return *this;
  }


                                                 
  ResInfoType getResInfoType() const {
    return ResInfoType(util::bextract(m_token, 11u, 2u));
  }

  OpToken& setResInfoType(ResInfoType type) {
    m_token = util::binsert(m_token, uint32_t(type), 11u, 2u);
    return *this;
  }


                                                        
  SyncFlags getSyncFlags() const {
    return SyncFlags(util::bextract(m_token, 11u, 4u));
  }

  OpToken& setSyncFlags(SyncFlags flags) {
    m_token = util::binsert(m_token, uint32_t(flags), 11u, 4u);
    return *this;
  }


                                                            
  GlobalFlags getGlobalFlags() const {
    return GlobalFlags(util::bextract(m_token, 11u, 13u));
  }

  OpToken& setGlobalFlags(GlobalFlags flags) {
    m_token = util::binsert(m_token, uint32_t(flags), 11u, 13u);
    return *this;
  }


                                                                
  InterpolationMode getInterpolationMode() const {
    return InterpolationMode(util::bextract(m_token, 11u, 4u));
  }

  OpToken& setInterpolationMode(InterpolationMode mode) {
    m_token = util::binsert(m_token, uint32_t(mode), 11u, 4u);
    return *this;
  }


                                                                     
                                                                     
  PrimitiveTopology getPrimitiveTopology() const {
    return PrimitiveTopology(util::bextract(m_token, 11u, 7u));
  }

  OpToken& setPrimitiveTopology(PrimitiveTopology topology) {
    m_token = util::binsert(m_token, uint32_t(topology), 11u, 7u);
    return *this;
  }


                                                                   
                                                                  
  PrimitiveType getPrimitiveType() const {
    return PrimitiveType(util::bextract(m_token, 11u, 6u));
  }

  OpToken& setPrimitiveType(PrimitiveType type) {
    m_token = util::binsert(m_token, uint32_t(type), 11u, 6u);
    return *this;
  }


                                                                    
  TessDomain getTessellatorDomain() const {
    return TessDomain(util::bextract(m_token, 11u, 2u));
  }

  OpToken& setTessellatorDomain(TessDomain domain) {
    m_token = util::binsert(m_token, uint32_t(domain), 11u, 2u);
    return *this;
  }


                                                                                
  TessPartitioning getTessellatorPartitioning() const {
    return TessPartitioning(util::bextract(m_token, 11u, 3u));
  }

  OpToken& setTessellatorPartitioning(TessPartitioning partitioning) {
    m_token = util::binsert(m_token, uint32_t(partitioning), 11u, 3u);
    return *this;
  }


                                                          
                                                       
  TessOutput getTessellatorOutput() const {
    return TessOutput(util::bextract(m_token, 11u, 3u));
  }

  OpToken& setTessellatorOutput(TessOutput output) {
    m_token = util::binsert(m_token, uint32_t(output), 11u, 3u);
    return *this;
  }


                                                  
  uint32_t getControlPointCount() const {
    return util::bextract(m_token, 11u, 6u);
  }

  OpToken& getControlPointCount(uint32_t count) {
    m_token = util::binsert(m_token, count, 11u, 6u);
    return *this;
  }


                                                            
                           
  ResourceDim getResourceDim() const {
    return ResourceDim(util::bextract(m_token, 11u, 5u));
  }

  OpToken& setResourceDim(ResourceDim dim) {
    m_token = util::binsert(m_token, uint32_t(dim), 11u, 5u);
    return *this;
  }


                                    
  bool getCbvDynamicIndexingFlag() const {
    return util::bextract(m_token, 11u, 1u) != 0u;
  }

  OpToken& setCbvDynamicIndexingFlag(bool dynamicIndexing) {
    m_token = util::binsert(m_token, uint32_t(dynamicIndexing), 11u, 1u);
    return *this;
  }


                                                                   
  UavFlags getUavFlags() const {
    return UavFlags(util::bextract(m_token, 16u, 2u));
  }

  OpToken& setUavFlags(UavFlags flags) {
    m_token = util::binsert(m_token, uint32_t(flags), 16u, 2u);
    return *this;
  }


                                                                 
  SamplerMode getSamplerMode() const {
    return SamplerMode(util::bextract(m_token, 11u, 4u));
  }

  OpToken& setSamplerMode(SamplerMode mode) {
    m_token = util::binsert(m_token, uint32_t(mode), 11u, 4u);
    return *this;
  }


                                                              
                                                                 
  SampleControlToken getSampleControlToken() const {
    return m_sampleControls;
  }

  OpToken& setSampleControlToken(SampleControlToken controls) {
    m_sampleControls = controls;
    return *this;
  }


                                                          
                                                        
  ResourceDimToken getResourceDimToken() const {
    return m_resourceDim;
  }

  OpToken& setResourceDimToken(ResourceDimToken token) {
    m_resourceDim = token;
    return *this;
  }


                                                               
                                                             
                                                               
                             
  ResourceTypeToken getResourceTypeToken() const {
    return m_resourceType;
  }

  OpToken& setResourceTypeToken(ResourceTypeToken token) {
    m_resourceType = token;
    return *this;
  }


                                                        
                                  
  bool write(util::ByteWriter& writer) const;


                                             
  explicit operator bool () const {
    return m_token != 0u;
  }

private:

  uint32_t m_token  = 0u;
  uint32_t m_length = 0u;

  SampleControlToken    m_sampleControls = { };
  ResourceDimToken      m_resourceDim = { };
  ResourceTypeToken     m_resourceType = { };

  void resetOnError();

};

                         
enum class IndexType : uint32_t {
  eImm32              = 0u,
  eImm64              = 1u,
  eRelative           = 2u,
  eImm32PlusRelative  = 3u,
  eImm64PlusRelative  = 4u,
};

inline bool hasAbsoluteIndexing(IndexType type) {
  return type != IndexType::eRelative;
}

inline bool hasRelativeIndexing(IndexType type) {
  return type >= IndexType::eRelative;
}

                          
enum class ComponentCount : uint32_t {
  e0Component = 0u,
  e1Component = 1u,
  e4Component = 2u,
  eNComponent = 3u,
};


                          
enum class SelectionMode : uint32_t {
  eMask       = 0u,
  eSwizzle    = 1u,
  eSelect1    = 2u,
};


                            
enum class ExtendedOperandType : uint32_t {
  eNone       = 0u,
  eModifiers  = 1u,
};


                             
class OperandModifiers {

public:

  OperandModifiers() = default;

                                              
  explicit OperandModifiers(uint32_t token)
  : m_token(token) { }

                                                
  OperandModifiers(bool neg, bool abs, MinPrecision precision, bool nonuniform)
  : m_token(uint32_t(ExtendedOperandType::eModifiers) |
            uint32_t(neg ? (1u << 6u) : 0u) |
            uint32_t(abs ? (1u << 7u) : 0u) |
            (uint32_t(precision) << 14u) |
            uint32_t(nonuniform ? (1u << 17u) : 0u)) { }

                                         
  bool isNegated() const {
    return util::bextract(m_token, 6u, 1u) != 0u;
  }

                                         
  bool isAbsolute() const {
    return util::bextract(m_token, 7u, 1u) != 0u;
  }

                                                          
  MinPrecision getPrecision() const {
    return MinPrecision(util::bextract(m_token, 14u, 3u));
  }

                                                  
  bool isNonUniform() const {
    return util::bextract(m_token, 17u, 1u) != 0u;
  }

                                             
  bool operator == (const OperandModifiers& other) const { return m_token == other.m_token; }
  bool operator != (const OperandModifiers& other) const { return m_token != other.m_token; }

                                  
  explicit operator uint32_t () const {
    return m_token;
  }

                                                          
                                                        
  explicit operator bool () const {
    return m_token != 0u;
  }

private:

  uint32_t m_token = 0u;

};


                                                                    
                                                                  
                                 
enum class OperandKind : uint8_t {
  eNone   = 0u,
  eDstReg = 1u,
  eSrcReg = 2u,
  eImm32  = 3u,
  eIndex  = 4u,
  eExtra  = 5u,
};


                   
struct OperandInfo {
  OperandKind     kind = { };
  ir::ScalarType  type = ir::ScalarType::eUnknown;
};


                                                                
                                                                
                           
class Operand {
  constexpr static uint32_t MaxIndexDim = 3u;
public:

  Operand() = default;

                                                                 
                                                        
  Operand(OperandInfo info, RegisterType type, ComponentCount componentCount)
  : m_token(uint32_t(componentCount) | (uint32_t(type) << 12u)), m_info(info) { }

                                                                   
  Operand(util::ByteReader& reader, const OperandInfo& info, Instruction& op);


                                                                  
                                                                      
  OperandInfo getInfo() const {
    return m_info;
  }


                                
  ComponentCount getComponentCount() const {
    return ComponentCount(util::bextract(m_token, 0u, 2u));
  }

                                                                
                                                         
  SelectionMode getSelectionMode() const {
    return SelectionMode(util::bextract(m_token, 2u, 2u));
  }


                                                               
                                                               
  WriteMask getWriteMask() const;

                                                                 
                                                     
  Swizzle getSwizzle() const;

                                                      
  Operand& setWriteMask(WriteMask mask);

                                                   
  Operand& setSwizzle(Swizzle swizzle);

                                                               
                                                               
  Operand& setComponent(Component component);

                              
  RegisterType getRegisterType() const {
    return RegisterType(util::bextract(m_token, 12u, 8u));
  }

                                           
  uint32_t getIndexDimensions() const {
    return util::bextract(m_token, 20u, 2u);
  }

                                        
  Operand& setIndexDimensions(uint32_t n) {
    dxbc_spv_assert(n <= MaxIndexDim);

    m_token = util::binsert(m_token, n, 20u, 2u);
    return *this;
  }


                                                       
  IndexType getIndexType(uint32_t idx) const {
    return IndexType(util::bextract(m_token, 22u + 3u * idx, 3u));
  }

                                                                     
                                                                 
  uint32_t getIndex(uint32_t dim) const {
    return getImmediate<uint32_t>(dim);
  }

                                                                           
                                                                             
  uint32_t getIndexOperand(uint32_t dim) const {
    return hasRelativeIndexing(getIndexType(dim)) ? m_idx[dim] : -1u;
  }

                                                                          
                                                                         
  Operand& setIndex(uint32_t dim, uint32_t absolute, uint32_t relative);

                                                        
  Operand& addIndex(uint32_t absolute, uint32_t relative);

                              
  Operand& addIndex(uint32_t absolute) {
    return addIndex(absolute, -1u);
  }


                                                                   
                                                                    
                         
  template<typename T, std::enable_if_t<std::is_arithmetic_v<T>, bool> = true>
  T getImmediate(uint32_t idx) const {
    util::uint_type_t<T> data = { };

    if (getRegisterType() == RegisterType::eImm64) {
      data = util::uint_type_t<T>(m_imm.at(2u * idx + 0u));

      if constexpr (sizeof(data) == 8u)
        data |= util::uint_type_t<T>(m_imm.at(2u * idx + 1u)) << 32u;
    } else {
      data = util::uint_type_t<T>(m_imm.at(idx));
    }

    T result;
    std::memcpy(&result, &data, sizeof(result));
    return result;
  }

  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  T getImmediate(uint32_t idx) const {
    return T(getImmediate<std::underlying_type_t<T>>(idx));
  }


                                                                       
                                                               
  template<typename T, std::enable_if_t<(std::is_arithmetic_v<T>), bool> = true>
  Operand& setImmediate(uint32_t idx, T value) {
    auto type = getRegisterType();

    dxbc_spv_assert(type == RegisterType::eImm32 ||
                    type == RegisterType::eImm64);

    util::uint_type_t<T> data;
    std::memcpy(&data, &value, sizeof(data));

    if (type == RegisterType::eImm64) {
      uint32_t lo = uint32_t(data);
      uint32_t hi = 0u;

      if constexpr (sizeof(data) > sizeof(uint32_t))
        hi = uint32_t(data >> 32u);

      m_imm.at(2u * idx + 0u) = lo;
      m_imm.at(2u * idx + 1u) = hi;
    } else {
      m_imm.at(idx) = uint32_t(data);
    }

    return *this;
  }

  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  Operand& getImmediate(uint32_t idx, T value) const {
    return setImmediate(idx, std::underlying_type_t<T>(value));
  }



                                        
  OperandModifiers getModifiers() const {
    return m_modifiers;
  }

                             
  Operand& setModifiers(OperandModifiers modifiers) {
    m_modifiers = modifiers;
    return *this;
  }


                                                                   
                                                               
  bool write(util::ByteWriter& writer, const Instruction& op) const;


                                                           
                                                           
  explicit operator bool () const {
    return m_token != 0u;
  }

private:

  uint32_t                  m_token = 0u;
  OperandModifiers          m_modifiers = { };

  std::array<uint32_t, 4u>  m_imm = { };
  std::array<uint8_t, 4u>   m_idx = { };

  OperandInfo               m_info = { };

  Operand& setSelectionMode(SelectionMode mode);

  void resetOnError();

  static ExtendedOperandType extractExtendedOperandType(uint32_t token);

};


                                                          
                                                            
                       
struct InstructionLayout {
  util::small_vector<OperandInfo, 8u> operands = { };
};


                                                           
                                                            
class Instruction {

public:

  Instruction() = default;

                                                                    
                                                             
  explicit Instruction(OpCode opCode)
  : m_token(opCode) { }

                                                   
  explicit Instruction(OpToken token)
  : m_token(token) { }

                                               
  Instruction(util::ByteReader& reader, const ShaderInfo& info);


                               
  const OpToken& getOpToken() const {
    return m_token;
  }

                                                 
  uint32_t getDstCount() const {
    return uint32_t(m_dstOperands.size());
  }

                                            
  uint32_t getSrcCount() const {
    return uint32_t(m_srcOperands.size());
  }

                                               
  uint32_t getImmCount() const {
    return uint32_t(m_immOperands.size());
  }

                                           
  uint32_t getExtraCount() const {
    return uint32_t(m_extraOperands.size());
  }

                                     
  const Operand& getDst(uint32_t index) const {
    return getRawOperand(m_dstOperands.at(index));
  }

                                
  const Operand& getSrc(uint32_t index) const {
    return getRawOperand(m_srcOperands.at(index));
  }

                                   
  const Operand& getImm(uint32_t index) const {
    return getRawOperand(m_immOperands.at(index));
  }

                               
  const Operand& getExtra(uint32_t index) const {
    return getRawOperand(m_extraOperands.at(index));
  }

                                               
                                                  
  const Operand& getRawOperand(uint32_t index) const {
    dxbc_spv_assert(index < m_operands.size());
    return m_operands[index];
  }

                                                                
                                                               
                                                              
  uint32_t addOperand(const Operand& operand);


                                                           
                                                           
                                                        
  InstructionLayout getLayout(const ShaderInfo& info) const;


                                                                  
  bool write(util::ByteWriter& writer, const ShaderInfo& info) const;


                                                             
  std::pair<const uint32_t*, size_t> getCustomData() const {
    return std::make_pair(m_customData.data(), m_customData.size());
  }


                                            
  explicit operator bool () const {
    return bool(m_token);
  }

private:

  OpToken m_token = { };

  util::small_vector<uint8_t, 4u> m_dstOperands = { };
  util::small_vector<uint8_t, 8u> m_srcOperands = { };
  util::small_vector<uint8_t, 4u> m_immOperands = { };
  util::small_vector<uint8_t, 4u> m_extraOperands = { };

  util::small_vector<Operand, 16u> m_operands = { };

  std::vector<uint32_t> m_customData = { };

  void resetOnError();

};


                                                       
                                                     
class Parser {

public:

  Parser() = default;

  explicit Parser(util::ByteReader reader);

                                                                      
                                                                          
  ShaderInfo getShaderInfo() const {
    return m_info;
  }

                                                                     
                                                                          
  Instruction parseInstruction();

                                              
                                
  explicit operator bool () const {
    return m_reader.getRemaining();
  }

private:

  util::ByteReader m_reader;

  ShaderInfo m_info = { };

};


                                                                    
                                                         
class Builder {

public:

                                                  
  Builder(ShaderType type, uint32_t major, uint32_t minor);

  ~Builder();

                                           
  void add(Instruction ins);

                                          
  bool write(util::ByteWriter& writer) const;

private:

  ShaderInfo m_info;

  std::vector<Instruction> m_instructions;

};


std::ostream& operator << (std::ostream& os, ShaderType type);
std::ostream& operator << (std::ostream& os, const ShaderInfo& info);

}
