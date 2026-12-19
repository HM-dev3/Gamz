#pragma once

#include <map>

#include "dxbc_parser.h"
#include "dxbc_types.h"

#include "../ir/ir.h"
#include "../ir/ir_builder.h"

namespace dxbc_spv::dxbc {

class Converter;

                    
struct ResourceInfo {
                                
  RegisterType regType = { };

                      
  uint32_t regIndex = 0u;

                                                         
                                             
  uint32_t regSpace = 0u;

                                                                
                                                                
                                                                
                                
  uint32_t resourceIndex = 0u;
  uint32_t resourceCount = 0u;

                                    
  ir::ResourceKind kind = { };

                                        
    
                                                                     
                                                                  
                                                            
                                                                    
                                                                   
                                                                       
                                                                    
  ir::Type type = { };

                                                                         
  ir::SsaDef resourceDef = { };
  ir::SsaDef counterDef = { };
};


                                          
struct ResourceProperties {
                     
  ir::ResourceKind kind = { };

                           
  ir::ScalarType type = { };

                         
  ir::SsaDef descriptor = { };
};


                                 
struct ResourceKey {
  RegisterType  regType  = { };
  uint32_t      regIndex = 0u;

  bool operator == (const ResourceKey& other) const { return regType == other.regType && regIndex == other.regIndex; }
  bool operator != (const ResourceKey& other) const { return regType != other.regType || regIndex != other.regIndex; }
  bool operator <  (const ResourceKey& other) const { return regType < other.regType || (regType == other.regType && regIndex <  other.regIndex); }
  bool operator <= (const ResourceKey& other) const { return regType < other.regType || (regType == other.regType && regIndex <= other.regIndex); }
  bool operator >  (const ResourceKey& other) const { return regType > other.regType || (regType == other.regType && regIndex >  other.regIndex); }
  bool operator >= (const ResourceKey& other) const { return regType > other.regType || (regType == other.regType && regIndex >= other.regIndex); }
};


                                                                        
                                                                         
class ResourceMap {
  static constexpr uint32_t Sm50CbvCount = 14u;
  static constexpr uint32_t Sm50SamplerCount = 16u;
  static constexpr uint32_t Sm50SrvCount = 128u;
  static constexpr uint32_t Sm50UavCount = 64u;

  static constexpr uint32_t MaxCbvSize = 4096u;
public:

  explicit ResourceMap(Converter& converter);

  ~ResourceMap();

                                                                
                                
  bool handleDclConstantBuffer(ir::Builder& builder, const Instruction& op);

                                                     
  bool handleDclResourceRaw(ir::Builder& builder, const Instruction& op);

                                                            
  bool handleDclResourceStructured(ir::Builder& builder, const Instruction& op);

                                                   
  bool handleDclResourceTyped(ir::Builder& builder, const Instruction& op);

                                      
  bool handleDclSampler(ir::Builder& builder, const Instruction& op);

                                                            
  void setUavFlagsForLoad(ir::Builder& builder, const Instruction& op, const Operand& operand);
  void setUavFlagsForStore(ir::Builder& builder, const Instruction& op, const Operand& operand);
  void setUavFlagsForAtomic(ir::Builder& builder, const Instruction& op, const Operand& operand);

  void normalizeUavFlags(ir::Builder& builder);

                                                                
                                                                          
  ResourceProperties emitDescriptorLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);

                                                                     
  ir::SsaDef emitUavCounterDescriptorLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);

                                                                    
                                                                    
  ir::SsaDef emitConstantBufferLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          WriteMask               componentMask,
          ir::ScalarType          scalarType);

                                                                        
                                                                     
                                                
                                                                     
                                                                          
  std::pair<ir::SsaDef, ir::SsaDef> emitRawStructuredLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          ir::SsaDef              elementIndex,
          ir::SsaDef              elementOffset,
          WriteMask               componentMask,
          ir::ScalarType          scalarType);

                                                                        
                                                     
  bool emitRawStructuredStore(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          ir::SsaDef              elementIndex,
          ir::SsaDef              elementOffset,
          ir::SsaDef              data);

private:

  Converter&      m_converter;

  util::small_vector<ResourceInfo, 256u> m_resources;

  std::pair<ir::SsaDef, const ResourceInfo*> loadDescriptor(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          bool                    uavCounter);

  ResourceInfo* insertResourceInfo(
    const Instruction&            op,
    const Operand&                operand);

  ir::SsaDef declareUavCounter(
          ir::Builder&            builder,
          ResourceInfo&           resource);

  void emitDebugName(
          ir::Builder&            builder,
    const ResourceInfo*           info);

  bool matchesResource(
    const Instruction&            op,
    const Operand&                operand,
    const ResourceInfo&           info) const;

  void rewriteSm50ResourceAccess(
          ir::Builder&            builder,
    const ResourceInfo&           oldResource,
    const ResourceInfo&           newResource);

  ResourceInfo* declareSm50ResourceArray(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);

  ResourceInfo* getResourceInfo(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);

  static uint32_t determineSm50ResourceArraySize(
          RegisterType            type);

  static ir::UavFlags getUavFlags(
          ir::Builder&            builder,
    const ResourceInfo&           info);

  static void setUavFlags(
          ir::Builder&            builder,
    const ResourceInfo&           info,
          ir::UavFlags            flags);

  static std::optional<std::pair<ir::ResourceKind, ir::Type>> getResourceTypeForToken(
    const OpToken&                tok);

  static uint32_t computeRawStructuredAlignment(
          ir::Builder&            builder,
    const ResourceInfo&           resource,
          ir::SsaDef              elementOffset,
          WriteMask               components);

  static ir::UavFlags getInitialUavFlags(
    const Instruction&            op);

};

}
