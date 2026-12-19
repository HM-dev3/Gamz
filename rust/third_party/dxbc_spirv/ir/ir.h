#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <ostream>
#include <string>
#include <type_traits>
#include <utility>

#include "../util/util_debug.h"
#include "../util/util_flags.h"
#include "../util/util_hash.h"
#include "../util/util_float16.h"
#include "../util/util_small_vector.h"

namespace dxbc_spv::ir {

using util::float16_t;

class Op;

                                   
enum class ScalarType : uint8_t {
                                                            
  eVoid         = 0,

                                                            
                                                              
  eUnknown      = 1,

                                                     
  eBool         = 2,

                              
  eI8           = 3,
  eI16          = 4,
  eI32          = 5,
  eI64          = 6,

                                
  eU8           = 7,
  eU16          = 8,
  eU32          = 9,
  eU64          = 10,

                     
  eF16          = 11,
  eF32          = 12,
  eF64          = 13,

                                                                     
                                                            
  eMinI16       = 14,
  eMinU16       = 15,
  eMinF16       = 16,

  eMinF10       = 17,

                                                           
  eSampler      = 22,
  eCbv          = 23,
  eSrv          = 24,
  eUav          = 25,
  eUavCounter   = 26,
  eInputTarget  = 27,

  eCount
};

constexpr uint32_t ScalarTypeBits = 5u;
static_assert(uint8_t(ScalarType::eCount) <= (1u << ScalarTypeBits));


                                                                  
                                                              
inline uint32_t byteSize(ScalarType type) {
  switch (type) {
    case ScalarType::eI8:
    case ScalarType::eU8:
      return 1u;

    case ScalarType::eI16:
    case ScalarType::eU16:
    case ScalarType::eF16:
      return 2u;

    case ScalarType::eUnknown:
    case ScalarType::eI32:
    case ScalarType::eU32:
    case ScalarType::eF32:
      return 4u;

    case ScalarType::eI64:
    case ScalarType::eU64:
    case ScalarType::eF64:
      return 8u;

    default:
      return 0u;
  }
}

                                          
inline uint32_t bitWidth(ScalarType type) {
  return byteSize(type) * 8u;
}


                                                 
                                               
class BasicType {

public:

  explicit BasicType(ScalarType base, uint32_t size)
  : m_baseType  (uint8_t(base)),
    m_components(uint8_t(size ? size - 1u : 0u)),
    m_reserved  (0u) { }

  BasicType(ScalarType base)
  : BasicType(base, 0) { }

  BasicType()
  : BasicType(ScalarType::eVoid, 0) { }

                                        
  ScalarType getBaseType() const {
    return ScalarType(m_baseType);
  }

                                 
  uint32_t getVectorSize() const {
    if (isVoidType())
      return 0u;

    return m_components + 1u;
  }

                                           
  bool isScalar() const {
    return !m_components;
  }

                                                                         
  bool isVector() const {
    return m_components > 0u;
  }

                                          
  bool isVoidType() const {
    auto type = getBaseType();
    return type == ScalarType::eVoid;
  }

                                             
  bool isUnknownType() const {
    auto type = getBaseType();
    return type == ScalarType::eUnknown;
  }

                                             
  bool isBoolType() const {
    auto type = getBaseType();
    return type == ScalarType::eBool;
  }

                                                          
  bool isSignedIntType() const {
    auto type = getBaseType();

    return type == ScalarType::eI8
        || type == ScalarType::eI16
        || type == ScalarType::eI32
        || type == ScalarType::eI64
        || type == ScalarType::eMinI16;
  }

                                                             
  bool isUnsignedIntType() const {
    auto type = getBaseType();

    return type == ScalarType::eU8
        || type == ScalarType::eU16
        || type == ScalarType::eU32
        || type == ScalarType::eU64
        || type == ScalarType::eMinU16;
  }

                                                    
  bool isIntType() const {
    return isSignedIntType() || isUnsignedIntType();
  }

                                                 
  bool isFloatType() const {
    auto type = getBaseType();

    return type == ScalarType::eF16
        || type == ScalarType::eF32
        || type == ScalarType::eF64
        || type == ScalarType::eMinF16
        || type == ScalarType::eMinF10;
  }

                                                   
  bool isNumericType() const {
    return isFloatType() || isIntType() || isUnknownType();
  }

                                                              
  bool isMinPrecisionType() const {
    auto type = getBaseType();

    return type == ScalarType::eMinI16
        || type == ScalarType::eMinU16
        || type == ScalarType::eMinF16
        || type == ScalarType::eMinF10;
  }

                                                      
  bool isDescriptorType() const {
    auto type = getBaseType();

    return type == ScalarType::eSampler
        || type == ScalarType::eCbv
        || type == ScalarType::eSrv
        || type == ScalarType::eUav
        || type == ScalarType::eUavCounter
        || type == ScalarType::eInputTarget;
  }

                                          
  uint32_t byteSize() const {
    return ir::byteSize(getBaseType()) * getVectorSize();
  }

                                                        
  uint32_t byteAlignment() const {
    return ir::byteSize(getBaseType());
  }

                                  
  bool operator == (const BasicType& other) const {
    return m_baseType   == other.m_baseType
        && m_components == other.m_components;
  }

  bool operator != (const BasicType& other) const {
    return !(this->operator == (other));
  }

                                                         
  static BasicType from(bool, uint32_t n) { return BasicType(ScalarType::eBool, n); }

  static BasicType from(uint8_t,  uint32_t n) { return BasicType(ScalarType::eU8, n);  }
  static BasicType from(uint16_t, uint32_t n) { return BasicType(ScalarType::eU16, n); }
  static BasicType from(uint32_t, uint32_t n) { return BasicType(ScalarType::eU32, n); }
  static BasicType from(uint64_t, uint32_t n) { return BasicType(ScalarType::eU64, n); }

  static BasicType from(int8_t,  uint32_t n) { return BasicType(ScalarType::eI8, n);  }
  static BasicType from(int16_t, uint32_t n) { return BasicType(ScalarType::eI16, n); }
  static BasicType from(int32_t, uint32_t n) { return BasicType(ScalarType::eI32, n); }
  static BasicType from(int64_t, uint32_t n) { return BasicType(ScalarType::eI64, n); }

  static BasicType from(float16_t, uint32_t n) { return BasicType(ScalarType::eF16, n); }
  static BasicType from(float,     uint32_t n) { return BasicType(ScalarType::eF32, n); }
  static BasicType from(double,    uint32_t n) { return BasicType(ScalarType::eF64, n); }

private:

  uint8_t m_baseType   : 5;
  uint8_t m_components : 2;
  uint8_t m_reserved   : 1;

};


                        
  
                                                          
                                                          
                                                 
                                                               
  
                                                                         
                                      
  
                                                                               
                                                                            
                                                             
   
class Type {

public:

  static constexpr uint32_t MaxArrayDimensions = 3u;
  static constexpr uint32_t MaxStructMembers = 512u;

                              
  Type() { }

                                          
  Type(ScalarType base)
  : Type(BasicType(base)) { }

                                         
  Type(BasicType base) {
    if (!base.isVoidType())
      addStructMember(base);
  }

                                      
  Type(ScalarType base, uint32_t vectorSize)
  : Type(BasicType(base, vectorSize)) { }

                                  
  BasicType getBaseType(uint32_t memberIdx) const {
    return memberIdx < m_members.size() ? m_members[memberIdx] : BasicType();
  }

                                     
  bool isVoidType() const {
    return !m_dimensions && m_members.empty();
  }

                                                  
  bool isBasicType() const {
    return !m_dimensions && m_members.size() <= 1u;
  }

                                      
  bool isScalarType() const {
    return isBasicType() && getBaseType(0u).isScalar();
  }

                                        
  bool isVectorType() const {
    return isBasicType() && getBaseType(0u).isVector();
  }

                                                      
                                                  
  bool isStructType() const {
    return !m_dimensions && m_members.size() > 1u;
  }

                                    
  uint32_t getStructMemberCount() const {
    return m_members.size();
  }

                                         
  bool isArrayType() const {
    return m_dimensions > 0u;
  }

                                                           
                                   
  bool isSizedArray() const {
    return m_dimensions && m_sizes[m_dimensions - 1u] > 0u;
  }

                                                           
                                                           
  bool isUnboundedArray() const {
    return m_dimensions && m_sizes[m_dimensions - 1u] == 0u;
  }

                                                
  uint32_t getArrayDimensions() const {
    return m_dimensions;
  }

                                                             
                                                             
                                      
  uint32_t getArraySize(uint32_t dimension) const {
    return dimension < m_dimensions ? m_sizes[dimension] : 0u;
  }

                                                             
  void setArraySize(uint32_t dimension, uint32_t size) {
    if (dimension < m_dimensions)
      m_sizes[dimension] = size;
  }

                              
  Type& addStructMember(BasicType type);

                              
  Type& addStructMember(ScalarType type, uint32_t count) {
    return addStructMember(BasicType(type, count));
  }

                                                                          
  Type& addArrayDimension(uint32_t size);

                                       
  template<typename... T>
  Type& addArrayDimensions(T... args) {
    return (addArrayDimension(args), ...);
  }

                                                                       
                                                                     
  Type getSubType(uint32_t index) const;

                                                                
                                                             
  ScalarType resolveFlattenedType(uint32_t index) const;

                                                  
  uint32_t computeFlattenedScalarCount() const;

                                                                
                                                                 
                                                                 
                                     
  uint32_t computeTopLevelMemberCount() const;

                                                                  
                                   
  uint32_t computeScalarIndex(uint32_t member) const;

                                                                  
                                                             
  uint32_t byteSize() const;

                                                                   
                                                                    
  uint32_t byteAlignment() const;

                                               
  uint32_t byteOffset(uint32_t member) const;

                                  
  bool operator == (const Type& other) const;
  bool operator != (const Type& other) const;

private:

  uint16_t m_dimensions = 0;

  std::array<uint16_t, MaxArrayDimensions> m_sizes = { };
  util::small_vector<BasicType, 8u> m_members = { };

};


                                                 
  
                                                  
                                                     
   
enum class Construct : uint32_t {
  eNone                 = 0,
  eStructuredSelection  = 1,
  eStructuredLoop       = 2,
};


                     
enum class ResourceKind : uint32_t {
                                                                     
  eBufferTyped        = 0,
                                                                            
                                                                         
  eBufferStructured   = 1,
                                                         
  eBufferRaw          = 2,
                                                             
                                      
  eImage1D            = 3,
  eImage1DArray       = 4,
  eImage2D            = 5,
  eImage2DArray       = 6,
  eImage2DMS          = 7,
  eImage2DMSArray     = 8,
  eImageCube          = 9,
  eImageCubeArray     = 10,
  eImage3D            = 11,
};


                               
inline uint32_t resourceDimensions(ResourceKind kind) {
  switch (kind) {
    case ResourceKind::eBufferTyped:
    case ResourceKind::eBufferRaw:
    case ResourceKind::eBufferStructured:
    case ResourceKind::eImage1D:
    case ResourceKind::eImage1DArray:
      return 1u;

    case ResourceKind::eImage2D:
    case ResourceKind::eImage2DArray:
    case ResourceKind::eImageCube:
    case ResourceKind::eImageCubeArray:
    case ResourceKind::eImage2DMS:
    case ResourceKind::eImage2DMSArray:
      return 2u;

    case ResourceKind::eImage3D:
      return 3u;
  }

  dxbc_spv_unreachable();
  return 0u;
}


                                                                  
                                                                  
inline uint32_t resourceCoordComponentCount(ResourceKind kind) {
  switch (kind) {
    case ResourceKind::eBufferTyped:
    case ResourceKind::eBufferRaw:
    case ResourceKind::eImage1D:
    case ResourceKind::eImage1DArray:
      return 1u;

    case ResourceKind::eBufferStructured:
    case ResourceKind::eImage2D:
    case ResourceKind::eImage2DArray:
    case ResourceKind::eImage2DMS:
    case ResourceKind::eImage2DMSArray:
      return 2u;

    case ResourceKind::eImageCube:
    case ResourceKind::eImageCubeArray:
    case ResourceKind::eImage3D:
      return 3u;
  }

  dxbc_spv_unreachable();
  return 0u;
}


                                          
inline bool resourceIsLayered(ResourceKind kind) {
  return kind == ResourceKind::eImage1DArray
      || kind == ResourceKind::eImage2DArray
      || kind == ResourceKind::eImage2DMSArray
      || kind == ResourceKind::eImageCubeArray;
}


                                               
inline bool resourceIsMultisampled(ResourceKind kind) {
  return kind == ResourceKind::eImage2DMS
      || kind == ResourceKind::eImage2DMSArray;
}


                                           
inline bool resourceIsBuffer(ResourceKind kind) {
  return kind == ResourceKind::eBufferTyped
      || kind == ResourceKind::eBufferStructured
      || kind == ResourceKind::eBufferRaw;
}


                                        
inline bool resourceIsTyped(ResourceKind kind) {
  return kind != ResourceKind::eBufferStructured
      && kind != ResourceKind::eBufferRaw;
}


                                                                
enum class PrimitiveType : uint32_t {
                                                                           
  ePoints             = 0,
                                                           
                                                         
  eLines              = 1,
                                                 
  eLinesAdj           = 2,
                                                           
                                             
  eTriangles          = 3,
                                                     
  eTrianglesAdj       = 4,
                                                    
  eQuads              = 5,

                                                                
                                                               
                                                         
                                                         
  ePatch              = 6,
};


                                                        
inline PrimitiveType makePatchPrimitive(uint32_t vertexCount) {
  dxbc_spv_assert(vertexCount >= 1u && vertexCount <= 32u);

  return PrimitiveType(uint32_t(PrimitiveType::ePatch) + vertexCount);
}


                                                
inline uint32_t primitiveVertexCount(PrimitiveType type) {
  switch (type) {
    case PrimitiveType::ePoints: return 1u;
    case PrimitiveType::eLines: return 2u;
    case PrimitiveType::eLinesAdj: return 4u;
    case PrimitiveType::eTriangles: return 3u;
    case PrimitiveType::eTrianglesAdj: return 6u;

    default: {
      uint32_t patchSize = uint32_t(type) - uint32_t(PrimitiveType::ePatch);

      dxbc_spv_assert(patchSize >= 1u && patchSize <= 32u);
      return patchSize;
    }
  }
}


                                              
enum class TessWindingOrder : uint32_t {
  eCcw = 0u,
  eCw  = 1u,
};


                                
enum class TessPartitioning : uint32_t {
  eInteger    = 0u,
  eFractOdd   = 1u,
  eFractEven  = 2u,
};


                                           
enum class BuiltIn : uint32_t {
                                                                    
                                                                 
                                                           
  ePosition           = 0u,
                                                                 
  eClipDistance       = 1u,
                                                                 
  eCullDistance       = 2u,
                                                                    
                                      
  eVertexId           = 3u,
                                                             
                                               
  eInstanceId         = 4u,
                                                              
                                                              
                               
  ePrimitiveId        = 5u,
                                                                      
  eLayerIndex         = 6u,
                                                                 
  eViewportIndex      = 7u,
                                               
  eGsVertexCountIn    = 8u,
                                                                              
  eGsInstanceId       = 9u,
                                                                       
                          
  eTessControlPointCountIn = 10u,
                                                                                
  eTessControlPointId = 11u,
                                                                  
                                           
  eTessCoord          = 12u,
                                                                            
  eTessFactorInner    = 13u,
                                                                            
  eTessFactorOuter    = 14u,
                                                                          
  eSampleCount        = 15u,
                                                                
                                                                    
  eSampleId           = 16u,
                                                                      
                                                                      
                                                                      
                                                 
  eSamplePosition     = 17u,
                                                                           
                                                                          
  eSampleMask         = 18u,
                                                                           
  eIsFrontFace        = 19u,
                                                                         
                        
  eDepth              = 20u,
                                                                         
                                      
  eStencilRef         = 21u,
                                                                           
                                    
  eIsFullyCovered     = 22u,
                                                                           
                                 
  eWorkgroupId        = 23u,
                                                               
                                                 
  eGlobalThreadId     = 24u,
                                                              
                                                 
  eLocalThreadId      = 25u,
                                                                   
                                      
  eLocalThreadIndex   = 26u,
                                               
  ePointSize          = 27u,
                                    
  eTessFactorLimit    = 28u,
                                                
  ePointCoord         = 29u,
                                                 
                                        
                                               
                                              
  eLegacyAlphaTest    = 30u,
                                          
                             
                                            
                             
                                
                              
                            
  eLegacyFog          = 31u,
                                           
                                      
                                                  
  eLegacyClipPlanes   = 32u,
                                                 
                                           
                                     
                                
                                   
  eLegacyPointArgs    = 33u,
                                              
                                                 
                                
                                                                   
                                                                      
                                                                
                                                                         
                                                            
  eLegacySamplerState = 34u,
                                                                   
                                                                    
                                   
                        
                            
  eLegacyTextureStage = 35u,
                                                        
  eLegacyConstBool    = 36u,
                                                            
  eLegacyConstInt     = 37u,
                                                          
  eLegacyConstFloat   = 38u,
};


                                      
enum class LegacyAlphaTestLayout : uint32_t {
  eAlphaCompareOp   = 0u,
  eAlphaPrecision   = 1u,
  eAlphaRef         = 2u,
};

Type makeLegacyAlphaTestType();

                               
enum class LegacyFogLayout : uint32_t {
  eFogEnable        = 0u,
  eFogUseZ          = 1u,
  eFogMode          = 2u,
  eFogColor         = 3u,
  eFogScale         = 4u,
  eFogEnd           = 5u,
  eFogDensity       = 6u,
};

Type makeLegacyFogType();

                                      
enum class LegacyClipPlaneLayout : uint32_t {
  eClipPlaneCount   = 0u,
  eClipPlane0       = 1u,
  eClipPlane1       = 2u,
  eClipPlane2       = 3u,
  eClipPlane3       = 4u,
  eClipPlane4       = 5u,
  eClipPlane5       = 6u,
};

Type makeLegacyClipPlaneType();

                                      
enum class LegacyPointArgsLayout : uint32_t {
  eIsPointSprite    = 0u,
  ePointSize        = 1u,
  ePointSizeMin     = 2u,
  ePointSizeMax     = 3u,
};

Type makeLegacyPointArgsType();

                                  
enum class LegacySamplerStateLayout : uint32_t {
  eTextureType      = 0u,
  eUseDepthCompare  = 1u,
  eUseProjection    = 2u,
  eIsNull           = 3u,
  eUseGather        = 4u,
  eDrefClamp        = 5u,
  eDrefScale        = 6u,
};

Type makeLegacySamplerStateType(uint32_t count);

                                      
enum class LegacyTextureStageLayout : uint32_t {
  eBumpMat0         = 0u,
  eBumpMat1         = 1u,
  eBumpScale        = 2u,
  eBumpOffset       = 3u,
};

Type makeLegacyTextureStageType(uint32_t count);

                            
enum class AtomicOp : uint32_t {
  eLoad             = 0u,
  eStore            = 1u,
  eExchange         = 2u,
  eCompareExchange  = 3u,
  eAdd              = 4u,
  eSub              = 5u,
  eSMin             = 6u,
  eSMax             = 7u,
  eUMin             = 8u,
  eUMax             = 9u,
  eAnd              = 10u,
  eOr               = 11u,
  eXor              = 12u,
  eInc              = 13u,
  eDec              = 14u,
};


                
enum class UavFlag : uint32_t {
  eCoherent           = (1u << 0),
  eReadOnly           = (1u << 1),
  eWriteOnly          = (1u << 2),
  eRasterizerOrdered  = (1u << 3),
  eFixedFormat        = (1u << 4),

  eFlagEnum           = 0u
};

using UavFlags = util::Flags<UavFlag>;


                               
enum class InterpolationMode : uint32_t {
  eFlat             = (1u << 0),
  eCentroid         = (1u << 1),
  eSample           = (1u << 2),
  eNoPerspective    = (1u << 3),

  eFlagEnum         = 0u
};

using InterpolationModes = util::Flags<InterpolationMode>;


                         
enum class ShaderStage : uint32_t {
  ePixel            = (1u << 0),
  eVertex           = (1u << 1),
  eGeometry         = (1u << 2),
  eHull             = (1u << 3),
  eDomain           = (1u << 4),
  eCompute          = (1u << 5),

  eFlagEnum         = 0u
};

using ShaderStageMask = util::Flags<ShaderStage>;


            
enum class Scope : uint8_t {
  eThread           = 0u,
  eQuad             = 1u,
  eSubgroup         = 2u,
  eWorkgroup        = 3u,
  eGlobal           = 4u,
};


                        
enum class MemoryType : uint32_t {
  eLds              = (1u << 0),
  eUav              = (1u << 1),

  eFlagEnum         = 0
};

using MemoryTypeFlags = util::Flags<MemoryType>;


                                
enum class RoundMode : uint32_t {
  eZero             = (1u << 0),
  eNearestEven      = (1u << 1),
  eNegativeInf      = (1u << 2),
  ePositiveInf      = (1u << 3),

  eFlagEnum         = 0u
};

using RoundModes = util::Flags<RoundMode>;

                                 
enum class DenormMode : uint32_t {
  eFlush            = (1u << 0),
  ePreserve         = (1u << 1),

  eFlagEnum         = 0u
};

using DenormModes = util::Flags<DenormMode>;


                      
enum class DerivativeMode : uint32_t {
  eDefault          = 0u,
  eCoarse           = 1u,
  eFine             = 2u,
};


                     
enum class RovScope : uint32_t {
  eSample           = (1u << 0),
  ePixel            = (1u << 1),
  eVrsBlock         = (1u << 2),

  eFlagEnum         = 0u
};

using RovScopes = util::Flags<RovScope>;


                                                                      
class SsaDef {

public:

  SsaDef() = default;

                                    
  explicit SsaDef(uint32_t id)
  : m_id(id) { }

                                                                            
                                                                             
  uint32_t getId() const {
    return m_id;
  }

                                              
  explicit operator bool () const {
    return m_id > 0u;
  }

  bool operator == (const SsaDef& other) const { return m_id == other.m_id; }
  bool operator != (const SsaDef& other) const { return m_id != other.m_id; }
  bool operator >= (const SsaDef& other) const { return m_id >= other.m_id; }
  bool operator <= (const SsaDef& other) const { return m_id <= other.m_id; }
  bool operator >  (const SsaDef& other) const { return m_id >  other.m_id; }
  bool operator <  (const SsaDef& other) const { return m_id <  other.m_id; }

private:

  uint32_t m_id = 0u;

};


              
enum class OpCode : uint16_t {
  eUnknown                      = 0u,

  eEntryPoint                   = 1u,
  eSemantic                     = 2u,
  eDebugName                    = 3u,
  eDebugMemberName              = 4u,

  eConstant                     = 8u,
  eUndef                        = 9u,

  eSetCsWorkgroupSize           = 16u,
  eSetGsInstances               = 17u,
  eSetGsInputPrimitive          = 18u,
  eSetGsOutputVertices          = 19u,
  eSetGsOutputPrimitive         = 20u,
  eSetPsEarlyFragmentTest       = 21u,
  eSetPsDepthGreaterEqual       = 22u,
  eSetPsDepthLessEqual          = 23u,
  eSetTessPrimitive             = 24u,
  eSetTessDomain                = 25u,
  eSetTessControlPoints         = 26u,
  eSetFpMode                    = 27u,

  eDclInput                     = 32u,
  eDclInputBuiltIn              = 33u,
  eDclOutput                    = 34u,
  eDclOutputBuiltIn             = 35u,
  eDclSpecConstant              = 36u,
  eDclPushData                  = 37u,
  eDclSampler                   = 38u,
  eDclCbv                       = 39u,
  eDclSrv                       = 40u,
  eDclUav                       = 41u,
  eDclUavCounter                = 42u,
  eDclLds                       = 43u,
  eDclScratch                   = 44u,
  eDclTmp                       = 45u,
  eDclParam                     = 46u,
  eDclXfb                       = 47u,
  eDclInputTarget               = 48u,

                                                       
  eLastDeclarative              = 63u,

  eFunction                     = 64u,
  eFunctionEnd                  = 65u,
  eFunctionCall                 = 66u,

  eLabel                        = 96u,
  eBranch                       = 97u,
  eBranchConditional            = 98u,
  eSwitch                       = 99u,
  eUnreachable                  = 100u,
  eReturn                       = 101u,
  ePhi                          = 102u,

  eScopedIf                     = 128u,
  eScopedElse                   = 129u,
  eScopedEndIf                  = 130u,
  eScopedLoop                   = 131u,
  eScopedLoopBreak              = 132u,
  eScopedLoopContinue           = 133u,
  eScopedEndLoop                = 134u,
  eScopedSwitch                 = 135u,
  eScopedSwitchCase             = 136u,
  eScopedSwitchDefault          = 137u,
  eScopedSwitchBreak            = 138u,
  eScopedEndSwitch              = 139u,

  eBarrier                      = 160u,

  eConvertFtoF                  = 192u,
  eConvertFtoI                  = 193u,
  eConvertItoF                  = 194u,
  eConvertItoI                  = 195u,
  eConvertF32toPackedF16        = 196u,
  eConvertPackedF16toF32        = 197u,
  eCast                         = 198u,
  eConsumeAs                    = 199u,

                         
  eCompositeExtract             = 225u,
  eCompositeConstruct           = 226u,

  eCheckSparseAccess            = 256u,

  eParamLoad                    = 288u,
  eTmpLoad                      = 289u,
  eTmpStore                     = 290u,
  eScratchLoad                  = 291u,
  eScratchStore                 = 292u,
  eLdsLoad                      = 293u,
  eLdsStore                     = 294u,
  ePushDataLoad                 = 295u,
  eInputTargetLoad              = 296u,
  eInputLoad                    = 297u,
  eOutputLoad                   = 298u,
  eOutputStore                  = 299u,
  eDescriptorLoad               = 300u,
  eBufferLoad                   = 301u,
  eBufferStore                  = 302u,
  eBufferQuerySize              = 303u,
  eMemoryLoad                   = 304u,
  eMemoryStore                  = 305u,
  eConstantLoad                 = 306u,

  eLdsAtomic                    = 320u,
  eBufferAtomic                 = 321u,
  eImageAtomic                  = 322u,
  eCounterAtomic                = 323u,
  eMemoryAtomic                 = 324u,

  eImageLoad                    = 352u,
  eImageStore                   = 353u,
  eImageQuerySize               = 354u,
  eImageQueryMips               = 355u,
  eImageQuerySamples            = 356u,
  eImageSample                  = 357u,
  eImageGather                  = 358u,
  eImageComputeLod              = 359u,

  ePointer                      = 384u,

  eEmitVertex                   = 416u,
  eEmitPrimitive                = 417u,

  eDemote                       = 448u,

  eInterpolateAtCentroid        = 480u,
  eInterpolateAtSample          = 481u,
  eInterpolateAtOffset          = 482u,

  eDerivX                       = 512u,
  eDerivY                       = 513u,

  eRovScopedLockBegin           = 544u,
  eRovScopedLockEnd             = 545u,

  eFEq                          = 576u,
  eFNe                          = 577u,
  eFLt                          = 578u,
  eFLe                          = 579u,
  eFGt                          = 580u,
  eFGe                          = 581u,
  eFIsNan                       = 582u,
  eIEq                          = 583u,
  eINe                          = 584u,
  eSLt                          = 585u,
  eSLe                          = 586u,
  eSGt                          = 587u,
  eSGe                          = 588u,
  eULt                          = 589u,
  eULe                          = 590u,
  eUGt                          = 591u,
  eUGe                          = 592u,

  eBAnd                         = 608u,
  eBOr                          = 609u,
  eBEq                          = 610u,
  eBNe                          = 611u,
  eBNot                         = 612u,

  eSelect                       = 640u,

  eFAbs                         = 672u,
  eFNeg                         = 673u,
  eFAdd                         = 674u,
  eFSub                         = 675u,
  eFMul                         = 676u,
  eFMulLegacy                   = 677u,
  eFMad                         = 678u,
  eFMadLegacy                   = 679u,
  eFDiv                         = 680u,
  eFRcp                         = 681u,
  eFSqrt                        = 682u,
  eFRsq                         = 683u,
  eFExp2                        = 684u,
  eFLog2                        = 685u,
  eFFract                       = 686u,
  eFRound                       = 687u,
  eFMin                         = 688u,
  eFMax                         = 689u,
  eFDot                         = 690u,
  eFDotLegacy                   = 691u,
  eFClamp                       = 692u,
  eFSin                         = 693u,
  eFCos                         = 694u,
  eFPow                         = 695u,
  eFPowLegacy                   = 696u,
  eFSgn                         = 697u,
  eFDotAdd                      = 698u,
  eFDotAddLegacy                = 699u,
  eFLog2Legacy                  = 700u,

  eIAnd                         = 704u,
  eIOr                          = 705u,
  eIXor                         = 706u,
  eINot                         = 707u,
  eIBitInsert                   = 708u,
  eUBitExtract                  = 709u,
  eSBitExtract                  = 710u,
  eIShl                         = 711u,
  eSShr                         = 712u,
  eUShr                         = 713u,
  eIBitCount                    = 714u,
  eIBitReverse                  = 715u,
  eIFindLsb                     = 716u,
  eSFindMsb                     = 717u,
  eUFindMsb                     = 718u,

  eIAdd                         = 736u,
  eIAddCarry                    = 737u,
  eISub                         = 738u,
  eISubBorrow                   = 739u,
  eIAbs                         = 740u,
  eINeg                         = 741u,
  eIMul                         = 742u,
  eSMulExtended                 = 743u,
  eUMulExtended                 = 744u,
  eUDiv                         = 745u,
  eUMod                         = 746u,
  eSMin                         = 747u,
  eSMax                         = 748u,
  eSClamp                       = 749u,
  eUMin                         = 750u,
  eUMax                         = 751u,
  eUClamp                       = 752u,
  eUMSad                        = 753u,

  eDrain                        = 992u,

  eEvalIsSame                   = 993u,

  Count
};

constexpr uint32_t OpCodeBits = 10;
static_assert(uint16_t(OpCode::Count) <= (1u << OpCodeBits));


                      
enum class OpFlag : uint8_t {
                                                          
                                                    
  ePrecise = (1u << 0),
                                                                 
                                                                  
                                                                 
                                                         
  eInvariant = (1u << 1),
                                                      
                                           
  eNonUniform = (1u << 2),
                                                 
                                              
  eSparseFeedback = (1u << 3),
                                                      
                                      
  eNoNan = (1u << 4),
                                                      
                                                           
  eNoInf = (1u << 5),
                                                     
                                       
  eNoSz = (1u << 6),
                                                           
  eInBounds = (1u << 7u),

  eFlagEnum = 0
};

using OpFlags = util::Flags<OpFlag>;


                                                                  
                                                   
class Operand {

public:

  Operand() = default;

                                       
  explicit Operand(SsaDef def) : m_data(def.getId()) { }
  explicit Operand(const Op* op);

                                        
  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  explicit Operand(T v) : Operand(std::underlying_type_t<T>(v)) { }

                                        
  template<typename T, T V = T::eFlagEnum>
  explicit Operand(util::Flags<T> v) : Operand(typename util::Flags<T>::IntType(v)) { }

                                     
  explicit Operand(bool v) : Operand(v ? 1u : 0u) { }

                                            
  explicit Operand(int8_t v) : Operand(uint64_t(v)) { }
  explicit Operand(int16_t v) : Operand(uint64_t(v)) { }
  explicit Operand(int32_t v) : Operand(uint64_t(v)) { }
  explicit Operand(int64_t v) : Operand(uint64_t(v)) { }

                                              
  explicit Operand(uint8_t v) : m_data(v) { }
  explicit Operand(uint16_t v) : m_data(v) { }
  explicit Operand(uint32_t v) : m_data(v) { }
  explicit Operand(uint64_t v) : m_data(v) { }

                                          
  explicit Operand(float16_t v) : Operand(v.data) { }

                                          
  explicit Operand(float v) {
    uint32_t dw = 0u;
    std::memcpy(&dw, &v, sizeof(dw));

    m_data = dw;
  }

                                          
  explicit Operand(double v) {
    std::memcpy(&m_data, &v, sizeof(m_data));
  }

                                                   
  explicit operator SsaDef() const {
    return SsaDef(m_data);
  }

                                
  explicit operator bool() const {
    return bool(m_data);
  }

                                      
  explicit operator float16_t() const {
    return float16_t::fromRaw(m_data);
  }

                                      
  explicit operator float() const {
    uint32_t dw = m_data;

    float f;
    std::memcpy(&f, &dw, sizeof(f));
    return f;
  }

                                      
  explicit operator double() const {
    double d;
    std::memcpy(&d, &m_data, sizeof(d));
    return d;
  }

                                        
  explicit operator int8_t() const { return int8_t(m_data); }
  explicit operator int16_t() const { return int16_t(m_data); }
  explicit operator int32_t() const { return int32_t(m_data); }
  explicit operator int64_t() const { return int64_t(m_data); }

                                          
  explicit operator uint8_t() const { return uint8_t(m_data); }
  explicit operator uint16_t() const { return uint16_t(m_data); }
  explicit operator uint32_t() const { return uint32_t(m_data); }
  explicit operator uint64_t() const { return uint64_t(m_data); }

                              
  template<typename T, std::enable_if_t<std::is_enum_v<T>, bool> = true>
  explicit operator T() const {
    return T(std::underlying_type_t<T>(*this));
  }

                                        
  template<typename T, T V = T::eFlagEnum>
  explicit operator util::Flags<T> () const {
    return util::Flags<T>(typename util::Flags<T>::IntType(*this));
  }

                                                            
  bool getToString(std::string& str) const;

  bool operator == (const Operand& other) const { return m_data == other.m_data; }
  bool operator != (const Operand& other) const { return m_data != other.m_data; }

private:

  uint64_t m_data = 0u;

};

static_assert(sizeof(Operand) == sizeof(uint64_t));


                         
class Op {
  constexpr static uint32_t MaxEmbeddedOperands = 11u;
public:

  Op() = default;

  Op(OpCode opCode, OpFlags flags, Type resultType, uint32_t operandCount, const Operand* operands)
  : m_opCode(opCode), m_flags(flags)
  , m_resultType(resultType) {
    if (operands) {
      for (uint32_t i = 0u; i < operandCount; i++)
        m_operands.push_back(operands[i]);
    } else {
      m_operands.resize(operandCount);
    }
  }

  Op(OpCode opCode, Type resultType)
  : Op(opCode, OpFlags(), resultType, 0u, nullptr) { }

  explicit Op(OpCode opCode)
  : Op(opCode, Type()) { }

  Op             (const Op&) = default;
  Op& operator = (const Op&) = default;

  Op(Op&& other)
  : m_def         (std::exchange(other.m_def, SsaDef()))
  , m_opCode      (std::exchange(other.m_opCode, OpCode::eUnknown))
  , m_flags       (std::exchange(other.m_flags, OpFlags()))
  , m_resultType  (std::exchange(other.m_resultType, Type()))
  , m_operands    (std::move(other.m_operands)) { }

  Op& operator = (Op&& other) {
    m_def         = std::exchange(other.m_def, SsaDef());
    m_opCode      = std::exchange(other.m_opCode, OpCode::eUnknown);
    m_flags       = std::exchange(other.m_flags, OpFlags());
    m_resultType  = std::exchange(other.m_resultType, Type());
    m_operands    = std::move(other.m_operands);
    return *this;
  }

                                                                            
                                                                           
                                                                        
                                                                     
  SsaDef getDef() const {
    return m_def;
  }

                        
  OpCode getOpCode() const {
    return m_opCode;
  }

                       
  OpFlags getFlags() const {
    return m_flags;
  }

                                    
  uint32_t getOperandCount() const {
    return uint32_t(m_operands.size());
  }

                               
  Operand getOperand(uint32_t operandIdx) const {
    return operandIdx < getOperandCount()
      ? m_operands[operandIdx]
      : Operand();
  }

                             
  const Type& getType() const {
    return m_resultType;
  }

                                                                
  Op& setOpCode(OpCode opCode) {
    m_opCode = opCode;
    return *this;
  }

                            
  Op& setType(Type type) {
    m_resultType = std::move(type);
    return *this;
  }

                   
  Op& setFlags(OpFlags flags) {
    m_flags = flags;
    return *this;
  }

                          
  Op& setResultType(const Type& type) {
    m_resultType = type;
    return *this;
  }

                                                         
  template<typename T>
  Op& addOperand(T arg) {
    m_operands.push_back(Operand(arg));
    return *this;
  }

                                   
  template<typename T, typename... Tx>
  Op& addOperands(T arg, Tx... args) {
    return addOperand(arg).addOperands(args...);
  }

                            
  Op& addOperands() {
    return *this;
  }

                                                
  Op& addLiteralString(const char* string);

                                       
  template<typename T>
  Op& setOperand(uint32_t index, T arg) {
    dxbc_spv_assert(index < getOperandCount());

    m_operands[index] = Operand(arg);
    return *this;
  }

                                                                        
                                                                       
                 
  Op& setSsaDef(SsaDef def) {
    m_def = def;
    return *this;
  }

                                                  
  bool isDeclarative() const {
    return m_opCode <= OpCode::eLastDeclarative;
  }

                                                  
  bool isConstant() const {
    return m_opCode == OpCode::eConstant;
  }

                                                          
  bool isUndef() const {
    return m_opCode == OpCode::eUndef;
  }

                                                     
  explicit operator bool () const {
    return m_opCode != OpCode::eUnknown;
  }

                                                                           
                                                                          
                                                            
  uint32_t getFirstLiteralOperandIndex() const;

                                                                     
                                                          
  std::string getLiteralString(uint32_t index) const;

                                                                            
                                                                                
  bool isEquivalent(const Op& other) const;

                                             
  static Op EntryPoint(SsaDef function, ShaderStage stage) {
    return Op(OpCode::eEntryPoint, Type())
      .addOperand(function)
      .addOperand(stage);
  };

  static Op EntryPoint(SsaDef controlPointFunction, SsaDef patchConstantFunction, ShaderStage stage) {
    return Op(OpCode::eEntryPoint, Type())
      .addOperand(controlPointFunction)
      .addOperand(patchConstantFunction)
      .addOperand(stage);
  };

                                                         
  template<typename T>
  static Op Constant(T v) {
    auto t = Type(BasicType::from(T(), 1u));
    return Op(OpCode::eConstant, t).addOperand(v);
  }

  template<typename T>
  static Op Constant(T v0, T v1) {
    auto t = Type(BasicType::from(T(), 2u));
    return Op(OpCode::eConstant, t)
      .addOperand(v0)
      .addOperand(v1);
  }

  template<typename T>
  static Op Constant(T v0, T v1, T v2) {
    auto t = Type(BasicType::from(T(), 3u));
    return Op(OpCode::eConstant, t)
      .addOperand(v0)
      .addOperand(v1)
      .addOperand(v2);
  }

  template<typename T>
  static Op Constant(T v0, T v1, T v2, T v3) {
    auto t = Type(BasicType::from(T(), 4u));
    return Op(OpCode::eConstant, t)
      .addOperand(v0)
      .addOperand(v1)
      .addOperand(v2)
      .addOperand(v3);
  }

  static Op Undef(const Type& type) {
    return Op(OpCode::eUndef, type);
  }

                                           
  static Op DebugName(SsaDef def, const char* name) {
    return Op(OpCode::eDebugName, Type())
      .addOperand(def)
      .addLiteralString(name);
  }

  static Op DebugMemberName(SsaDef def, uint32_t member, const char* name) {
    return Op(OpCode::eDebugMemberName, Type())
      .addOperand(def)
      .addOperand(member)
      .addLiteralString(name);
  }

  static Op Semantic(SsaDef def, uint32_t index, const char* name) {
    return Op(OpCode::eSemantic, Type())
      .addOperand(def)
      .addOperand(index)
      .addLiteralString(name);
  }

                                            
  static Op DclInput(Type type, SsaDef entryPoint, uint32_t location, uint32_t component) {
    return Op(OpCode::eDclInput, type)
      .addOperand(entryPoint)
      .addOperand(location)
      .addOperand(component);
  }

  static Op DclInput(Type type, SsaDef entryPoint, uint32_t location, uint32_t component, InterpolationModes interpolation) {
    return Op(OpCode::eDclInput, type)
      .addOperand(entryPoint)
      .addOperand(location)
      .addOperand(component)
      .addOperand(interpolation);
  }

  static Op DclInputBuiltIn(Type type, SsaDef entryPoint, BuiltIn builtin) {
    return Op(OpCode::eDclInputBuiltIn, type)
      .addOperand(entryPoint)
      .addOperand(builtin);
  }

  static Op DclInputBuiltIn(Type type, SsaDef entryPoint, BuiltIn builtin, InterpolationModes interpolation) {
    return Op(OpCode::eDclInputBuiltIn, type)
      .addOperand(entryPoint)
      .addOperand(builtin)
      .addOperand(interpolation);
  }

  static Op DclOutput(Type type, SsaDef entryPoint, uint32_t location, uint32_t component) {
    return Op(OpCode::eDclOutput, type)
      .addOperand(entryPoint)
      .addOperand(location)
      .addOperand(component);
  }

  static Op DclOutput(Type type, SsaDef entryPoint, uint32_t location, uint32_t component, uint32_t gsStream) {
    return Op(OpCode::eDclOutput, type)
      .addOperand(entryPoint)
      .addOperand(location)
      .addOperand(component)
      .addOperand(gsStream);
  }

  static Op DclOutputBuiltIn(Type type, SsaDef entryPoint, BuiltIn builtin) {
    return Op(OpCode::eDclOutputBuiltIn, type)
      .addOperand(entryPoint)
      .addOperand(builtin);
  }

  static Op DclOutputBuiltIn(Type type, SsaDef entryPoint, BuiltIn builtin, uint32_t gsStream) {
    return Op(OpCode::eDclOutputBuiltIn, type)
      .addOperand(entryPoint)
      .addOperand(builtin)
      .addOperand(gsStream);
  }

  template<typename T>
  static Op DclSpecConstant(Type type, SsaDef entryPoint, uint32_t specId, T defaultValue) {
    return Op(OpCode::eDclSpecConstant, type)
      .addOperand(entryPoint)
      .addOperand(specId)
      .addOperand(defaultValue);
  }

  static Op DclPushData(Type type, SsaDef entryPoint, uint32_t offset, ShaderStageMask stageMask) {
    return Op(OpCode::eDclPushData, type)
      .addOperand(entryPoint)
      .addOperand(offset)
      .addOperand(stageMask);
  }

  static Op DclSampler(SsaDef entryPoint, uint32_t regSpace, uint32_t regIdx, uint32_t count) {
    return Op(OpCode::eDclSampler, Type())
      .addOperand(entryPoint)
      .addOperand(regSpace)
      .addOperand(regIdx)
      .addOperand(count);
  }

  static Op DclCbv(Type type, SsaDef entryPoint, uint32_t regSpace, uint32_t regIdx, uint32_t count) {
    return Op(OpCode::eDclCbv, type)
      .addOperand(entryPoint)
      .addOperand(regSpace)
      .addOperand(regIdx)
      .addOperand(count);
  }

  static Op DclSrv(Type type, SsaDef entryPoint, uint32_t regSpace, uint32_t regIdx, uint32_t count, ResourceKind kind) {
    return Op(OpCode::eDclSrv, type)
      .addOperand(entryPoint)
      .addOperand(regSpace)
      .addOperand(regIdx)
      .addOperand(count)
      .addOperand(kind);
  }

  static Op DclUav(Type type, SsaDef entryPoint, uint32_t regSpace, uint32_t regIdx, uint32_t count, ResourceKind kind, UavFlags flags) {
    return Op(OpCode::eDclUav, type)
      .addOperand(entryPoint)
      .addOperand(regSpace)
      .addOperand(regIdx)
      .addOperand(count)
      .addOperand(kind)
      .addOperand(flags);
  }

  static Op DclUavCounter(SsaDef entryPoint, SsaDef uav) {
    return Op(OpCode::eDclUavCounter, ScalarType::eU32)
      .addOperand(entryPoint)
      .addOperand(uav);
  }

  static Op DclLds(Type type, SsaDef entryPoint) {
    return Op(OpCode::eDclLds, type)
      .addOperand(entryPoint);
  }

  static Op DclScratch(Type type, SsaDef entryPoint) {
    return Op(OpCode::eDclScratch, type)
      .addOperand(entryPoint);
  }

  static Op DclTmp(Type type, SsaDef entryPoint) {
    return Op(OpCode::eDclTmp, type)
      .addOperand(entryPoint);
  }

  static Op DclParam(Type type) {
    return Op(OpCode::eDclParam, type);
  }

  static Op DclXfb(SsaDef output, uint32_t buffer, uint32_t stride, uint32_t offset) {
    return Op(OpCode::eDclXfb, Type())
      .addOperand(output)
      .addOperand(buffer)
      .addOperand(stride)
      .addOperand(offset);
  }

  static Op DclInputTarget(Type type, SsaDef entryPoint, uint32_t regSpace, uint32_t regIdx, uint32_t count, ResourceKind kind, int32_t rtIndex) {
    return Op(OpCode::eDclInputTarget, type)
      .addOperand(entryPoint)
      .addOperand(regSpace)
      .addOperand(regIdx)
      .addOperand(count)
      .addOperand(kind)
      .addOperand(rtIndex);
  }

                                              
  static Op SetCsWorkgroupSize(SsaDef def, uint32_t x, uint32_t y, uint32_t z) {
    return Op(OpCode::eSetCsWorkgroupSize, Type())
      .addOperand(def)
      .addOperand(x)
      .addOperand(y)
      .addOperand(z);
  }

  static Op SetGsInstances(SsaDef def, uint32_t n) {
    return Op(OpCode::eSetGsInstances, Type())
      .addOperand(def)
      .addOperand(n);
  }

  static Op SetGsInputPrimitive(SsaDef def, PrimitiveType type) {
    return Op(OpCode::eSetGsInputPrimitive, Type())
      .addOperand(def)
      .addOperand(type);
  }

  static Op SetGsOutputVertices(SsaDef def, uint32_t n) {
    return Op(OpCode::eSetGsOutputVertices, Type())
      .addOperand(def)
      .addOperand(n);
  }

  static Op SetGsOutputPrimitive(SsaDef def, PrimitiveType type, uint32_t streamMask) {
    return Op(OpCode::eSetGsOutputPrimitive, Type())
      .addOperand(def)
      .addOperand(type)
      .addOperand(streamMask);
  }

  static Op SetPsEarlyFragmentTest(SsaDef def) {
    return Op(OpCode::eSetPsEarlyFragmentTest, Type()).addOperand(def);
  }

  static Op SetPsDepthGreaterEqual(SsaDef def) {
    return Op(OpCode::eSetPsDepthGreaterEqual, Type()).addOperand(def);
  }

  static Op SetPsDepthLessEqual(SsaDef def) {
    return Op(OpCode::eSetPsDepthLessEqual, Type()).addOperand(def);
  }

  static Op SetTessPrimitive(SsaDef def, PrimitiveType type, TessWindingOrder winding, TessPartitioning partitioning) {
    return Op(OpCode::eSetTessPrimitive, Type())
      .addOperand(def)
      .addOperand(type)
      .addOperand(winding)
      .addOperand(partitioning);
  }

  static Op SetTessDomain(SsaDef def, PrimitiveType domain) {
   return Op(OpCode::eSetTessDomain, Type())
      .addOperand(def)
      .addOperand(domain);
  }

  static Op SetTessControlPoints(SsaDef def, uint32_t inCount, uint32_t outCount) {
    return Op(OpCode::eSetTessControlPoints, Type())
      .addOperand(def)
      .addOperand(inCount)
      .addOperand(outCount);
  }

  static Op SetFpMode(SsaDef entryPoint, ScalarType type, OpFlags flags, RoundMode roundMode, DenormMode denormMode) {
    return Op(OpCode::eSetFpMode, type).setFlags(flags)
      .addOperand(entryPoint)
      .addOperand(roundMode)
      .addOperand(denormMode);
  }

                                                 
  static Op Function(Type type) {
    return Op(OpCode::eFunction, type);
  }

  static Op FunctionEnd() {
    return Op(OpCode::eFunctionEnd, Type());
  }

  static Op FunctionCall(Type type, SsaDef function) {
    return Op(OpCode::eFunctionCall, type)
      .addOperand(function);
  }

  Op& addParam(SsaDef param) {
    return addOperand(param);
  }

                                                        
  static Op Label() {
    return Op(OpCode::eLabel, Type())
      .addOperand(Construct::eNone);
  }

  static Op LabelSelection(SsaDef mergeBlock) {
    return Op(OpCode::eLabel, Type())
      .addOperand(mergeBlock)
      .addOperand(Construct::eStructuredSelection);
  }

  static Op LabelLoop(SsaDef mergeBlock, SsaDef continueBlock) {
    return Op(OpCode::eLabel, Type())
      .addOperand(mergeBlock)
      .addOperand(continueBlock)
      .addOperand(Construct::eStructuredLoop);
  }

  static Op Branch(SsaDef block) {
    return Op(OpCode::eBranch, Type())
      .addOperand(block);
  }

  static Op BranchConditional(SsaDef cond, SsaDef trueBlock, SsaDef falseBlock) {
    return Op(OpCode::eBranchConditional, Type())
      .addOperand(cond)
      .addOperand(trueBlock)
      .addOperand(falseBlock);
  }

  static Op Switch(SsaDef value, SsaDef defaultBlock) {
    return Op(OpCode::eSwitch, Type())
      .addOperand(value)
      .addOperand(defaultBlock);
  }

  Op& addCase(SsaDef value, SsaDef block) {
    return addOperand(value)
          .addOperand(block);
  }

  static Op Unreachable() {
    return Op(OpCode::eUnreachable, Type());
  }

  static Op Phi(Type type) {
    return Op(OpCode::ePhi, type);
  }

  Op& addPhi(SsaDef block, SsaDef value) {
    return addOperand(block)
          .addOperand(value);
  }

  static Op Return() {
    return Op(OpCode::eReturn, Type());
  }

  static Op Return(Type type, SsaDef value) {
    return Op(OpCode::eReturn, type)
      .addOperand(value);
  }

  static Op ScopedIf(SsaDef endRef, SsaDef cond) {
    return Op(OpCode::eScopedIf, Type())
      .addOperand(endRef)
      .addOperand(cond);
  }

  static Op ScopedElse(SsaDef construct) {
    return Op(OpCode::eScopedElse, Type())
      .addOperand(construct);
  }

  static Op ScopedEndIf(SsaDef construct) {
    return Op(OpCode::eScopedEndIf, Type())
      .addOperand(construct);
  }

  static Op ScopedLoop(SsaDef endRef) {
    return Op(OpCode::eScopedLoop, Type())
      .addOperand(endRef);
  }

  static Op ScopedLoopBreak(SsaDef construct) {
    return Op(OpCode::eScopedLoopBreak, Type())
      .addOperand(construct);
  }

  static Op ScopedLoopContinue(SsaDef construct) {
    return Op(OpCode::eScopedLoopContinue, Type())
      .addOperand(construct);
  }

  static Op ScopedEndLoop(SsaDef construct) {
    return Op(OpCode::eScopedEndLoop, Type())
      .addOperand(construct);
  }

  static Op ScopedSwitch(SsaDef endRef, SsaDef value) {
    return Op(OpCode::eScopedSwitch, Type())
      .addOperand(endRef)
      .addOperand(value);
  }

  template<typename T, std::enable_if_t<std::is_integral_v<T>, bool> = true>
  static Op ScopedSwitchCase(SsaDef construct, T literal) {
    return Op(OpCode::eScopedSwitchCase, Type())
      .addOperand(construct)
      .addOperand(Operand(literal));
  }

  static Op ScopedSwitchDefault(SsaDef construct) {
    return Op(OpCode::eScopedSwitchDefault, Type())
      .addOperand(construct);
  }

  static Op ScopedSwitchBreak(SsaDef construct) {
    return Op(OpCode::eScopedSwitchBreak, Type())
      .addOperand(construct);
  }

  static Op ScopedEndSwitch(SsaDef construct) {
    return Op(OpCode::eScopedEndSwitch, Type())
      .addOperand(construct);
  }

  static Op Barrier(Scope execScope, Scope memScope, MemoryTypeFlags memTypes) {
    return Op(OpCode::eBarrier, Type())
      .addOperand(execScope)
      .addOperand(memScope)
      .addOperand(memTypes);
  }

  static Op ConvertFtoF(Type type, SsaDef value) {
    return Op(OpCode::eConvertFtoF, type)
      .addOperand(value);
  }

  static Op ConvertFtoI(Type type, SsaDef value) {
    return Op(OpCode::eConvertFtoI, type)
      .addOperand(value);
  }

  static Op ConvertItoF(Type type, SsaDef value) {
    return Op(OpCode::eConvertItoF, type)
      .addOperand(value);
  }

  static Op ConvertItoI(Type type, SsaDef value) {
    return Op(OpCode::eConvertItoI, type)
      .addOperand(value);
  }

  static Op ConvertF32toPackedF16(Type type, SsaDef value) {
    return Op(OpCode::eConvertF32toPackedF16, type)
      .addOperand(value);
  }

  static Op ConvertPackedF16toF32(Type type, SsaDef value) {
    return Op(OpCode::eConvertPackedF16toF32, type)
      .addOperand(value);
  }

  static Op Cast(Type type, SsaDef value) {
    return Op(OpCode::eCast, type)
      .addOperand(value);
  }

  static Op ConsumeAs(Type type, SsaDef value) {
    return Op(OpCode::eConsumeAs, type)
      .addOperand(value);
  }

  static Op CompositeExtract(Type type, SsaDef composite, SsaDef address) {
    return Op(OpCode::eCompositeExtract, type)
      .addOperand(composite)
      .addOperand(address);
  }

  template<typename... T>
  static Op CompositeConstruct(Type type, T... args) {
    return Op(OpCode::eCompositeConstruct, type)
      .addOperands(SsaDef(args)...);
  }

  static Op CheckSparseAccess(SsaDef feedback) {
    return Op(OpCode::eCheckSparseAccess, ScalarType::eBool)
      .addOperand(feedback);
  }

  static Op ParamLoad(Type type, SsaDef function, SsaDef decl) {
    return Op(OpCode::eParamLoad, type)
      .addOperand(function)
      .addOperand(decl);
  }

  static Op TmpLoad(Type type, SsaDef decl) {
    return Op(OpCode::eTmpLoad, type)
      .addOperand(decl);
  }

  static Op TmpStore(SsaDef decl, SsaDef value) {
    return Op(OpCode::eTmpStore, Type())
      .addOperand(decl)
      .addOperand(value);
  }

  static Op ScratchLoad(Type type, SsaDef decl, SsaDef address) {
    return Op(OpCode::eScratchLoad, type)
      .addOperand(decl)
      .addOperand(address);
  }

  static Op ScratchStore(SsaDef decl, SsaDef address, SsaDef value) {
    return Op(OpCode::eScratchStore, Type())
      .addOperand(decl)
      .addOperand(address)
      .addOperand(value);
  }

  static Op LdsLoad(Type type, SsaDef decl, SsaDef address) {
    return Op(OpCode::eLdsLoad, type)
      .addOperand(decl)
      .addOperand(address);
  }

  static Op LdsStore(SsaDef decl, SsaDef address, SsaDef value) {
    return Op(OpCode::eLdsStore, Type())
      .addOperand(decl)
      .addOperand(address)
      .addOperand(value);
  }

  static Op PushDataLoad(Type type, SsaDef decl, SsaDef address) {
    return Op(OpCode::ePushDataLoad, type)
      .addOperand(decl)
      .addOperand(address);
  }

  static Op InputTargetLoad(Type type, SsaDef descriptor, SsaDef sample) {
    return Op(OpCode::eInputTargetLoad, type)
      .addOperand(descriptor)
      .addOperand(sample);
  }

  static Op InputLoad(Type type, SsaDef decl, SsaDef address) {
    return Op(OpCode::eInputLoad, type)
      .addOperand(decl)
      .addOperand(address);
  }

  static Op OutputLoad(Type type, SsaDef decl, SsaDef address) {
    return Op(OpCode::eOutputLoad, type)
      .addOperand(decl)
      .addOperand(address);
  }

  static Op OutputStore(SsaDef decl, SsaDef address, SsaDef value) {
    return Op(OpCode::eOutputStore, Type())
      .addOperand(decl)
      .addOperand(address)
      .addOperand(value);
  }

  static Op DescriptorLoad(Type type, SsaDef decl, SsaDef index) {
    return Op(OpCode::eDescriptorLoad, type)
      .addOperand(decl)
      .addOperand(index);
  }

  static Op BufferLoad(Type type, SsaDef descriptor, SsaDef address, uint32_t alignment) {
    return Op(OpCode::eBufferLoad, type)
      .addOperand(descriptor)
      .addOperand(address)
      .addOperand(alignment);
  }

  static Op BufferStore(SsaDef descriptor, SsaDef address, SsaDef value, uint32_t alignment) {
    return Op(OpCode::eBufferStore, Type())
      .addOperand(descriptor)
      .addOperand(address)
      .addOperand(value)
      .addOperand(alignment);
  }

  static Op BufferQuerySize(SsaDef descriptor) {
    return Op(OpCode::eBufferQuerySize, ScalarType::eU32)
      .addOperand(descriptor);
  }

  static Op MemoryLoad(Type type, SsaDef pointer, SsaDef address, uint32_t alignment) {
    return Op(OpCode::eMemoryLoad, type)
      .addOperand(pointer)
      .addOperand(address)
      .addOperand(alignment);
  }

  static Op MemoryStore(SsaDef pointer, SsaDef address, SsaDef value, uint32_t alignment) {
    return Op(OpCode::eMemoryStore, Type())
      .addOperand(pointer)
      .addOperand(address)
      .addOperand(value)
      .addOperand(alignment);
  }

  static Op ConstantLoad(Type type, SsaDef constant, SsaDef address) {
    return Op(OpCode::eConstantLoad, type)
      .addOperand(constant)
      .addOperand(address);
  }

  static Op LdsAtomic(AtomicOp op, Type type, SsaDef decl, SsaDef address, SsaDef operands) {
    return Op(OpCode::eLdsAtomic, type)
      .addOperand(decl)
      .addOperand(address)
      .addOperand(operands)
      .addOperand(op);
  }

  static Op BufferAtomic(AtomicOp op, Type type, SsaDef descriptor, SsaDef address, SsaDef operands) {
    return Op(OpCode::eBufferAtomic, type)
      .addOperand(descriptor)
      .addOperand(address)
      .addOperand(operands)
      .addOperand(op);
  }

  static Op ImageAtomic(AtomicOp op, Type type, SsaDef descriptor, SsaDef layer, SsaDef coord, SsaDef operands) {
    return Op(OpCode::eImageAtomic, type)
      .addOperand(descriptor)
      .addOperand(layer)
      .addOperand(coord)
      .addOperand(operands)
      .addOperand(op);
  }

  static Op CounterAtomic(AtomicOp op, Type type, SsaDef descriptor) {
    return Op(OpCode::eCounterAtomic, type)
      .addOperand(descriptor)
      .addOperand(op);
  }

  static Op MemoryAtomic(AtomicOp op, Type type, SsaDef pointer, SsaDef address, SsaDef operands) {
    return Op(OpCode::eMemoryAtomic, type)
      .addOperand(pointer)
      .addOperand(address)
      .addOperand(operands)
      .addOperand(op);
  }

  static Op ImageLoad(Type type, SsaDef descriptor, SsaDef mip, SsaDef layer, SsaDef coord, SsaDef sample, SsaDef offset) {
    return Op(OpCode::eImageLoad, type)
      .addOperand(descriptor)
      .addOperand(mip)
      .addOperand(layer)
      .addOperand(coord)
      .addOperand(sample)
      .addOperand(offset);
  }

  static Op ImageStore(SsaDef descriptor, SsaDef layer, SsaDef coord, SsaDef value) {
    return Op(OpCode::eImageStore, Type())
      .addOperand(descriptor)
      .addOperand(layer)
      .addOperand(coord)
      .addOperand(value);
  }

  static Op ImageQuerySize(Type type, SsaDef descriptor, SsaDef mip) {
    return Op(OpCode::eImageQuerySize, type)
      .addOperand(descriptor)
      .addOperand(mip);
  }

  static Op ImageQueryMips(Type type, SsaDef descriptor) {
    return Op(OpCode::eImageQueryMips, type)
      .addOperand(descriptor);
  }

  static Op ImageQuerySamples(Type type, SsaDef descriptor) {
    return Op(OpCode::eImageQuerySamples, type)
      .addOperand(descriptor);
  }

  static Op ImageSample(Type type, SsaDef descriptor, SsaDef sampler,
      SsaDef layer, SsaDef coord, SsaDef offset, SsaDef lodIndex, SsaDef lodBias, SsaDef lodClamp,
      SsaDef derivX, SsaDef derivY, SsaDef depthValue) {
    return Op(OpCode::eImageSample, type)
      .addOperand(descriptor)
      .addOperand(sampler)
      .addOperand(layer)
      .addOperand(coord)
      .addOperand(offset)
      .addOperand(lodIndex)
      .addOperand(lodBias)
      .addOperand(lodClamp)
      .addOperand(derivX)
      .addOperand(derivY)
      .addOperand(depthValue);
  }

  static Op ImageGather(Type type, SsaDef descriptor, SsaDef sampler,
      SsaDef layer, SsaDef coord, SsaDef offset, SsaDef depthValue, uint32_t component) {
    return Op(OpCode::eImageGather, type)
      .addOperand(descriptor)
      .addOperand(sampler)
      .addOperand(layer)
      .addOperand(coord)
      .addOperand(offset)
      .addOperand(depthValue)
      .addOperand(component);
  }

  static Op ImageComputeLod(Type type, SsaDef descriptor, SsaDef sampler, SsaDef coord) {
    return Op(OpCode::eImageComputeLod, type)
      .addOperand(descriptor)
      .addOperand(sampler)
      .addOperand(coord);
  }

  static Op Pointer(Type type, SsaDef address, UavFlags flags) {
    return Op(OpCode::ePointer, type)
      .addOperand(address)
      .addOperand(flags);
  }

  static Op EmitVertex(uint32_t stream) {
    return Op(OpCode::eEmitVertex, Type())
      .addOperand(stream);
  }

  static Op EmitPrimitive(uint32_t stream) {
    return Op(OpCode::eEmitPrimitive, Type())
      .addOperand(stream);
  }

  static Op Demote() {
    return Op(OpCode::eDemote, Type());
  }

  static Op InterpolateAtCentroid(Type type, SsaDef input, SsaDef address) {
    return Op(OpCode::eInterpolateAtCentroid, type)
      .addOperand(input)
      .addOperand(address);
  }

  static Op InterpolateAtSample(Type type, SsaDef input, SsaDef address, SsaDef sample) {
    return Op(OpCode::eInterpolateAtSample, type)
      .addOperand(input)
      .addOperand(address)
      .addOperand(sample);
  }

  static Op InterpolateAtOffset(Type type, SsaDef input, SsaDef address, SsaDef offset) {
    return Op(OpCode::eInterpolateAtOffset, type)
      .addOperand(input)
      .addOperand(address)
      .addOperand(offset);
  }

  static Op DerivX(Type type, SsaDef value, DerivativeMode mode) {
    return Op(OpCode::eDerivX, type)
      .addOperand(value)
      .addOperand(mode);
  }

  static Op DerivY(Type type, SsaDef value, DerivativeMode mode) {
    return Op(OpCode::eDerivY, type)
      .addOperand(value)
      .addOperand(mode);
  }

  static Op RovScopedLockBegin(MemoryTypeFlags memoryTypes, RovScope scope) {
    return Op(OpCode::eRovScopedLockBegin, Type())
      .addOperand(memoryTypes)
      .addOperand(scope);
  }

  static Op RovScopedLockEnd(MemoryTypeFlags memoryTypes) {
    return Op(OpCode::eRovScopedLockEnd, Type())
      .addOperand(memoryTypes);
  }

  static Op FEq(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFEq, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FNe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFNe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FLt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFLt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FLe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFLe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FGt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFGt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FGe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFGe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FIsNan(Type type, SsaDef a) {
    return Op(OpCode::eFIsNan, type)
      .addOperand(a);
  }

  static Op IEq(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIEq, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op INe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eINe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SLt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSLt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SLe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSLe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SGt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSGt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SGe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSGe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op ULt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eULt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op ULe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eULe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UGt(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUGt, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UGe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUGe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op BAnd(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eBAnd, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op BOr(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eBOr, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op BEq(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eBEq, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op BNe(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eBNe, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op BNot(Type type, SsaDef a) {
    return Op(OpCode::eBNot, type)
      .addOperand(a);
  }

  static Op Select(Type type, SsaDef cond, SsaDef t, SsaDef f) {
    return Op(OpCode::eSelect, type)
      .addOperand(cond)
      .addOperand(t)
      .addOperand(f);
  }

  static Op FAbs(Type type, SsaDef a) {
    return Op(OpCode::eFAbs, type)
      .addOperand(a);
  }

  static Op FNeg(Type type, SsaDef a) {
    return Op(OpCode::eFNeg, type)
      .addOperand(a);
  }

  static Op FAdd(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFAdd, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FSub(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFSub, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FMul(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFMul, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FMulLegacy(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFMulLegacy, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FMad(Type type, SsaDef a, SsaDef b, SsaDef c) {
    return Op(OpCode::eFMad, type)
      .addOperand(a)
      .addOperand(b)
      .addOperand(c);
  }

  static Op FMadLegacy(Type type, SsaDef a, SsaDef b, SsaDef c) {
    return Op(OpCode::eFMadLegacy, type)
      .addOperand(a)
      .addOperand(b)
      .addOperand(c);
  }

  static Op FDiv(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFDiv, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FRcp(Type type, SsaDef a) {
    return Op(OpCode::eFRcp, type)
      .addOperand(a);
  }

  static Op FSqrt(Type type, SsaDef a) {
    return Op(OpCode::eFSqrt, type)
      .addOperand(a);
  }

  static Op FRsq(Type type, SsaDef a) {
    return Op(OpCode::eFRsq, type)
      .addOperand(a);
  }

  static Op FExp2(Type type, SsaDef a) {
    return Op(OpCode::eFExp2, type)
      .addOperand(a);
  }

  static Op FLog2(Type type, SsaDef a) {
    return Op(OpCode::eFLog2, type)
      .addOperand(a);
  }

  static Op FLog2Legacy(Type type, SsaDef a) {
    return Op(OpCode::eFLog2Legacy, type)
      .addOperand(a);
  }

  static Op FFract(Type type, SsaDef a) {
    return Op(OpCode::eFFract, type)
      .addOperand(a);
  }

  static Op FRound(Type type, SsaDef a, RoundMode mode) {
    return Op(OpCode::eFRound, type)
      .addOperand(a)
      .addOperand(mode);
  }

  static Op FMin(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFMin, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FMax(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFMax, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FDot(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFDot, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FDotLegacy(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eFDotLegacy, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op FDotAdd(Type type, SsaDef a, SsaDef b, SsaDef c) {
    return Op(OpCode::eFDotAdd, type)
      .addOperand(a)
      .addOperand(b)
      .addOperand(c);
  }

  static Op FDotAddLegacy(Type type, SsaDef a, SsaDef b, SsaDef c) {
    return Op(OpCode::eFDotAddLegacy, type)
      .addOperand(a)
      .addOperand(b)
      .addOperand(c);
  }

  static Op FClamp(Type type, SsaDef a, SsaDef lo, SsaDef hi) {
    return Op(OpCode::eFClamp, type)
      .addOperand(a)
      .addOperand(lo)
      .addOperand(hi);
  }

  static Op FSin(Type type, SsaDef a) {
    return Op(OpCode::eFSin, type)
      .addOperand(a);
  }

  static Op FCos(Type type, SsaDef a) {
    return Op(OpCode::eFCos, type)
      .addOperand(a);
  }

  static Op FPow(Type type, SsaDef base, SsaDef exp) {
    return Op(OpCode::eFPow, type)
      .addOperand(base)
      .addOperand(exp);
  }

  static Op FPowLegacy(Type type, SsaDef base, SsaDef exp) {
    return Op(OpCode::eFPowLegacy, type)
      .addOperand(base)
      .addOperand(exp);
  }

  static Op FSgn(Type type, SsaDef a) {
    return Op(OpCode::eFSgn, type)
      .addOperand(a);
  }

  static Op IAnd(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIAnd, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op IOr(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIOr, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op IXor(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIXor, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op INot(Type type, SsaDef a) {
    return Op(OpCode::eINot, type)
      .addOperand(a);
  }

  static Op IBitInsert(Type type, SsaDef base, SsaDef insert, SsaDef offset, SsaDef count) {
    return Op(OpCode::eIBitInsert, type)
      .addOperand(base)
      .addOperand(insert)
      .addOperand(offset)
      .addOperand(count);
  }

  static Op UBitExtract(Type type, SsaDef base, SsaDef offset, SsaDef count) {
    return Op(OpCode::eUBitExtract, type)
      .addOperand(base)
      .addOperand(offset)
      .addOperand(count);
  }

  static Op SBitExtract(Type type, SsaDef base, SsaDef offset, SsaDef count) {
    return Op(OpCode::eSBitExtract, type)
      .addOperand(base)
      .addOperand(offset)
      .addOperand(count);
  }

  static Op IShl(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIShl, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SShr(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSShr, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UShr(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUShr, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op IBitCount(Type type, SsaDef a) {
    return Op(OpCode::eIBitCount, type)
      .addOperand(a);
  }

  static Op IBitReverse(Type type, SsaDef a) {
    return Op(OpCode::eIBitReverse, type)
      .addOperand(a);
  }

  static Op IFindLsb(Type type, SsaDef a) {
    return Op(OpCode::eIFindLsb, type)
      .addOperand(a);
  }

  static Op SFindMsb(Type type, SsaDef a) {
    return Op(OpCode::eSFindMsb, type)
      .addOperand(a);
  }

  static Op UFindMsb(Type type, SsaDef a) {
    return Op(OpCode::eUFindMsb, type)
      .addOperand(a);
  }

  static Op IAdd(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIAdd, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op IAddCarry(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIAddCarry, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op ISub(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eISub, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op ISubBorrow(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eISubBorrow, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op IAbs(Type type, SsaDef a) {
    return Op(OpCode::eIAbs, type)
      .addOperand(a);
  }

  static Op INeg(Type type, SsaDef a) {
    return Op(OpCode::eINeg, type)
      .addOperand(a);
  }

  static Op IMul(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eIMul, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SMulExtended(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSMulExtended, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UMulExtended(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUMulExtended, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UDiv(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUDiv, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UMod(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUMod, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SMin(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSMin, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SMax(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eSMax, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op SClamp(Type type, SsaDef a, SsaDef lo, SsaDef hi) {
    return Op(OpCode::eSClamp, type)
      .addOperand(a)
      .addOperand(lo)
      .addOperand(hi);
  }

  static Op UMin(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUMin, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UMax(Type type, SsaDef a, SsaDef b) {
    return Op(OpCode::eUMax, type)
      .addOperand(a)
      .addOperand(b);
  }

  static Op UClamp(Type type, SsaDef a, SsaDef lo, SsaDef hi) {
    return Op(OpCode::eUClamp, type)
      .addOperand(a)
      .addOperand(lo)
      .addOperand(hi);
  }

  static Op UMSad(Type type, SsaDef ref, SsaDef src, SsaDef accum) {
    return Op(OpCode::eUMSad, type)
      .addOperand(ref)
      .addOperand(src)
      .addOperand(accum);
  }

  template<typename T, typename... Tx>
  static Op Drain(Type type, T arg, Tx... args) {
    return Op(OpCode::eDrain, type)
      .addOperands(arg, args...);
  }

  template<typename... Tx>
  static Op EvalIsSame(Type type, Tx... args) {
    return Op(OpCode::eEvalIsSame, type)
      .addOperands(args...);
  }

private:

  SsaDef m_def = { };

  OpCode m_opCode = OpCode::eUnknown;
  OpFlags m_flags = { };

  Type m_resultType = { };

  util::small_vector<Operand, MaxEmbeddedOperands> m_operands = { };

};


inline Operand::Operand(const Op* op) {
  dxbc_spv_assert(!op || op->getDef());
  m_data = op ? op->getDef().getId() : 0u;
}

std::ostream& operator << (std::ostream& os, const ScalarType& ty);
std::ostream& operator << (std::ostream& os, const BasicType& ty);
std::ostream& operator << (std::ostream& os, const Type& ty);
std::ostream& operator << (std::ostream& os, const Construct& construct);
std::ostream& operator << (std::ostream& os, const ResourceKind& kind);
std::ostream& operator << (std::ostream& os, const PrimitiveType& primitive);
std::ostream& operator << (std::ostream& os, const TessWindingOrder& winding);
std::ostream& operator << (std::ostream& os, const TessPartitioning& partitioning);
std::ostream& operator << (std::ostream& os, const BuiltIn& builtIn);
std::ostream& operator << (std::ostream& os, const AtomicOp& atomicOp);
std::ostream& operator << (std::ostream& os, const UavFlag& flag);
std::ostream& operator << (std::ostream& os, const InterpolationMode& flag);
std::ostream& operator << (std::ostream& os, const ShaderStage& stage);
std::ostream& operator << (std::ostream& os, const Scope& stage);
std::ostream& operator << (std::ostream& os, const MemoryType& stage);
std::ostream& operator << (std::ostream& os, const DerivativeMode& stage);
std::ostream& operator << (std::ostream& os, const RovScope& scope);
std::ostream& operator << (std::ostream& os, const RoundMode& stage);
std::ostream& operator << (std::ostream& os, const DenormMode& stage);
std::ostream& operator << (std::ostream& os, const SsaDef& def);
std::ostream& operator << (std::ostream& os, const OpFlag& flag);
std::ostream& operator << (std::ostream& os, const OpCode& opCode);

}

namespace std {

template<>
struct hash<dxbc_spv::ir::SsaDef> {
  size_t operator () (const dxbc_spv::ir::SsaDef& value) const {
    return size_t(value.getId());
  }
};

template<>
struct hash<dxbc_spv::ir::BasicType> {
  size_t operator () (const dxbc_spv::ir::BasicType& type) const {
    return uint32_t(type.getBaseType()) | ((type.getVectorSize() - 1u) << dxbc_spv::ir::ScalarTypeBits);
  }
};

template<>
struct hash<dxbc_spv::ir::Type> {
  size_t operator () (const dxbc_spv::ir::Type& type) const {
    size_t v = type.getArrayDimensions();
    v = dxbc_spv::util::hash_combine(v, type.getStructMemberCount());

    for (uint32_t i = 0u; i < type.getArrayDimensions(); i++)
      v = dxbc_spv::util::hash_combine(v, type.getArraySize(i));

    for (uint32_t i = 0u; i < type.getStructMemberCount(); i++) {
      v = dxbc_spv::util::hash_combine(v,
        std::hash<dxbc_spv::ir::BasicType>()(type.getBaseType(i)));
    }

    return v;
  }
};

}
