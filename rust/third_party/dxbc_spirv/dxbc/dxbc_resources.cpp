#include "dxbc_converter.h"
#include "dxbc_resources.h"

#include "../ir/ir_utils.h"

namespace dxbc_spv::dxbc {

ResourceMap::ResourceMap(Converter& converter)
: m_converter (converter) {

}


ResourceMap::~ResourceMap() {

}


bool ResourceMap::handleDclConstantBuffer(ir::Builder& builder, const Instruction& op) {
                                                                    
    
                         
                                                                         
                                                                        
                                      
    
               
                                                                          
                                                                         
                                                                   
                                                       
                                     
     
  const auto& operand = op.getDst(0u);

  if (operand.getRegisterType() != RegisterType::eCbv)
    return m_converter.logOpError(op, "Instruction does not declare a valid constant buffer.");

  auto info = insertResourceInfo(op, operand);

  if (!info)
    return false;

                                                                         
                                                                      
                                                          
  uint32_t arraySize = 0u;

  if (!op.getOpToken().getCbvDynamicIndexingFlag()) {
    if (m_converter.isSm51())
      arraySize = op.getImm(0u).getImmediate<uint32_t>(0u);
    else
      arraySize = operand.getIndex(1u);
  }

  if (!arraySize)
    arraySize = MaxCbvSize;

  info->kind = ir::ResourceKind::eBufferStructured;
  info->type = ir::Type(ir::ScalarType::eUnknown, 4u).addArrayDimension(arraySize);
  info->resourceDef = builder.add(ir::Op::DclCbv(info->type, m_converter.getEntryPoint(),
    info->regSpace, info->resourceIndex, info->resourceCount));

  emitDebugName(builder, info);
  return true;
}


bool ResourceMap::handleDclResourceRaw(ir::Builder& builder, const Instruction& op) {
                                                                                
                                                   
                                           
     
  const auto& operand = op.getDst(0u);

  if (operand.getRegisterType() != RegisterType::eResource &&
      operand.getRegisterType() != RegisterType::eUav)
    return m_converter.logOpError(op, "Instruction does not declare a valid resource.");

  auto info = insertResourceInfo(op, operand);

  if (!info)
    return false;

  info->kind = ir::ResourceKind::eBufferRaw;
  info->type = ir::Type(ir::ScalarType::eUnknown)
    .addArrayDimension(0u);

  if (operand.getRegisterType() == RegisterType::eUav) {
    info->resourceDef = builder.add(ir::Op::DclUav(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind, getInitialUavFlags(op)));
  } else {
    info->resourceDef = builder.add(ir::Op::DclSrv(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind));
  }

  emitDebugName(builder, info);
  return true;
}


bool ResourceMap::handleDclResourceStructured(ir::Builder& builder, const Instruction& op) {
                                                                                
                                                   
                                                
                                           
     
  const auto& operand = op.getDst(0u);

  if (operand.getRegisterType() != RegisterType::eResource &&
      operand.getRegisterType() != RegisterType::eUav)
    return m_converter.logOpError(op, "Instruction does not declare a valid resource.");

  auto info = insertResourceInfo(op, operand);

  if (!info)
    return false;

                                        
  auto structSize = op.getImm(0u).getImmediate<uint32_t>(0u);

  info->kind = ir::ResourceKind::eBufferStructured;
  info->type = ir::Type(ir::ScalarType::eUnknown)
    .addArrayDimension(structSize / sizeof(uint32_t))
    .addArrayDimension(0u);

  if (operand.getRegisterType() == RegisterType::eUav) {
    info->resourceDef = builder.add(ir::Op::DclUav(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind, getInitialUavFlags(op)));
  } else {
    info->resourceDef = builder.add(ir::Op::DclSrv(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind));
  }

  emitDebugName(builder, info);
  return true;
}


bool ResourceMap::handleDclResourceTyped(ir::Builder& builder, const Instruction& op) {
                                                     
                                                   
                                                                
                                                                          
                                           
     
  const auto& operand = op.getDst(0u);

  if (operand.getRegisterType() != RegisterType::eResource &&
      operand.getRegisterType() != RegisterType::eUav)
    return m_converter.logOpError(op, "Instruction does not declare a valid resource.");

  auto info = insertResourceInfo(op, operand);

  if (!info)
    return false;

  auto resourceKind = resolveResourceDim(op.getOpToken().getResourceDim());

  if (!resourceKind)
    return m_converter.logOpError(op, "Invalid resource dimension: ", op.getOpToken().getResourceDim());

                                                                               
  ResourceTypeToken returnType(op.getImm(0u).getImmediate<uint32_t>(0u));

  info->kind = *resourceKind;
  info->type = resolveSampledType(returnType.x());

  if (info->type == ir::ScalarType::eUnknown)
    return m_converter.logOpError(op, "Invalid resource return type: ", returnType.x());

  if (operand.getRegisterType() == RegisterType::eUav) {
    info->resourceDef = builder.add(ir::Op::DclUav(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind, getInitialUavFlags(op)));
  } else {
    info->resourceDef = builder.add(ir::Op::DclSrv(info->type, m_converter.getEntryPoint(),
      info->regSpace, info->resourceIndex, info->resourceCount, info->kind));
  }

  emitDebugName(builder, info);
  return true;
}


bool ResourceMap::handleDclSampler(ir::Builder& builder, const Instruction& op) {
                                              
                                            
                                           
    
                                                                       
                                                                        
                                                               
     
  const auto& operand = op.getDst(0u);

  if (operand.getRegisterType() != RegisterType::eSampler)
    return m_converter.logOpError(op, "Instruction does not declare a valid sampler.");

  auto info = insertResourceInfo(op, operand);

  if (!info)
    return false;

  info->resourceDef = builder.add(ir::Op::DclSampler(m_converter.getEntryPoint(),
    info->regSpace, info->resourceIndex, info->resourceCount));

  emitDebugName(builder, info);
  return true;
}


void ResourceMap::setUavFlagsForLoad(ir::Builder& builder, const Instruction& op, const Operand& operand) {
  auto resource = getResourceInfo(builder, op, operand);

  dxbc_spv_assert(resource && resource->regType == RegisterType::eUav);

  auto flags = getUavFlags(builder, *resource);
  flags -= ir::UavFlag::eWriteOnly;

  setUavFlags(builder, *resource, flags);
}


void ResourceMap::setUavFlagsForStore(ir::Builder& builder, const Instruction& op, const Operand& operand) {
  auto resource = getResourceInfo(builder, op, operand);

  dxbc_spv_assert(resource && resource->regType == RegisterType::eUav);

  auto flags = getUavFlags(builder, *resource);
  flags -= ir::UavFlag::eReadOnly;

  setUavFlags(builder, *resource, flags);
}


void ResourceMap::setUavFlagsForAtomic(ir::Builder& builder, const Instruction& op, const Operand& operand) {
  auto resource = getResourceInfo(builder, op, operand);

  dxbc_spv_assert(resource && resource->regType == RegisterType::eUav);

  auto flags = getUavFlags(builder, *resource);
  flags -= ir::UavFlag::eReadOnly | ir::UavFlag::eWriteOnly;

  if (ir::resourceIsTyped(resource->kind))
    flags |= ir::UavFlag::eFixedFormat;

  setUavFlags(builder, *resource, flags);
}


void ResourceMap::normalizeUavFlags(ir::Builder& builder) {
                                                                            
                                                                            
                                      
  for (const auto& e : m_resources) {
    if (e.regType == RegisterType::eUav) {
      auto flags = getUavFlags(builder, e);

      if ((flags & ir::UavFlag::eReadOnly) && (flags & ir::UavFlag::eWriteOnly))
        setUavFlags(builder, e, flags - ir::UavFlag::eWriteOnly);
    }
  }
}


ResourceProperties ResourceMap::emitDescriptorLoad(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand) {
  auto [descriptor, info] = loadDescriptor(builder, op, operand, false);

  if (!info)
    return ResourceProperties();

  ResourceProperties result = { };

  if (info->regType != RegisterType::eSampler) {
    result.kind = info->kind;

    if (result.kind != ir::ResourceKind::eBufferRaw &&
        result.kind != ir::ResourceKind::eBufferStructured)
      result.type = info->type.getBaseType(0u).getBaseType();
  }

  result.descriptor = descriptor;
  return result;
}


ir::SsaDef ResourceMap::emitUavCounterDescriptorLoad(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand) {
  auto [descriptor, info] = loadDescriptor(builder, op, operand, true);

  if (!info)
    return ir::SsaDef();

  return descriptor;
}


ir::SsaDef ResourceMap::emitConstantBufferLoad(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand,
        WriteMask               componentMask,
        ir::ScalarType          scalarType) {
  auto [descriptor, resource] = loadDescriptor(builder, op, operand, false);

  if (!resource)
    return ir::SsaDef();

                                                                   
                                                        
  auto bufferType = resource->type.getBaseType(0u).getBaseType();

  auto index = m_converter.loadOperandIndex(builder, op, operand, m_converter.isSm51() ? 2u : 1u);
  auto readMask = operand.getSwizzle().getReadMask(componentMask);

  std::array<ir::SsaDef, 4u> components = { };

  if (readMask == ComponentBit::eAll) {
                                                                      
    auto result = builder.add(ir::Op::BufferLoad(
      ir::BasicType(bufferType, 4u), descriptor, index, 16u));

    for (uint32_t i = 0u; i < components.size(); i++)
      components[i] = extractFromVector(builder, result, i);
  } else {
                                                 
    constexpr uint32_t ComponentAlignments = 0x1214;

    while (readMask) {
                                                    
      auto block = extractConsecutiveComponents(readMask);
      auto blockType = ir::BasicType(bufferType, util::popcnt(uint8_t(block)));

                                        
      auto componentIndex = uint8_t(componentFromBit(block.first()));
      auto blockAlignment = 4u * util::bextract(ComponentAlignments, 4u * componentIndex, 4u);

                                                         
      auto address = builder.add(ir::Op::CompositeConstruct(
        ir::BasicType(ir::ScalarType::eU32, 2u), index,
        builder.makeConstant(uint32_t(componentIndex))));

                                                                        
      auto result = builder.add(ir::Op::BufferLoad(blockType, descriptor, address, blockAlignment));

      for (uint32_t i = 0u; i < blockType.getVectorSize(); i++)
        components[componentIndex + i] = extractFromVector(builder, result, i);

      readMask -= block;
    }
  }

                                             
  for (auto& scalar : components) {
    if (scalar && scalarType != bufferType)
      scalar = builder.add(ir::Op::ConsumeAs(scalarType, scalar));
  }

                           
  return composite(builder,
    makeVectorType(scalarType, componentMask),
    components.data(), operand.getSwizzle(), componentMask);
}


std::pair<ir::SsaDef, ir::SsaDef> ResourceMap::emitRawStructuredLoad(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand,
        ir::SsaDef              elementIndex,
        ir::SsaDef              elementOffset,
        WriteMask               componentMask,
        ir::ScalarType          scalarType) {
  auto [descriptor, resource] = loadDescriptor(builder, op, operand, false);

  if (!resource)
    return std::make_pair(ir::SsaDef(), ir::SsaDef());

  auto loadFlags = (operand.getRegisterType() == RegisterType::eUav) && m_converter.isPrecise(op)
    ? ir::OpFlags(ir::OpFlag::ePrecise)
    : ir::OpFlags();

  auto opCode = op.getOpToken().getOpCode();
  auto bufferType = resource->type.getBaseType(0u).getBaseType();

                                                                 
                                                                
  bool isSparse = (opCode == OpCode::eLdStructuredS || opCode == OpCode::eLdRawS) &&
    op.getDst(1u).getRegisterType() != RegisterType::eNull;
  auto readMask = operand.getSwizzle().getReadMask(componentMask);

  if (isSparse) {
    auto hiMask = 0xffu >> util::lzcnt8(uint8_t(readMask));
    auto loMask = 0xffu << util::tzcnt(uint8_t(readMask));

    readMask = WriteMask(hiMask & loMask);
  }

                                                             
  std::array<ir::SsaDef, 4u> components = { };

  ir::SsaDef sparseFeedback = { };

  while (readMask) {
                                                  
    auto block = extractConsecutiveComponents(readMask);
    auto blockType = ir::BasicType(bufferType, util::popcnt(uint8_t(block)));

    dxbc_spv_assert(!isSparse || readMask == block);

    auto resultType = isSparse
      ? m_converter.makeSparseFeedbackType(blockType)
      : ir::Type(blockType);

    auto blockAlignment = computeRawStructuredAlignment(builder, *resource, elementOffset, block);

    auto address = resource->kind == ir::ResourceKind::eBufferStructured
      ? m_converter.computeStructuredAddress(builder, elementIndex, elementOffset, block)
      : m_converter.computeRawAddress(builder, elementIndex, block);

                                                             
    sparseFeedback = { };
    ir::SsaDef result = builder.add(ir::Op::BufferLoad(resultType, descriptor, address, blockAlignment).setFlags(loadFlags));

    if (isSparse) {
      builder.setOpFlags(result, ir::OpFlag::eSparseFeedback);
      std::tie(sparseFeedback, result) = m_converter.decomposeResourceReturn(builder, result);
    }

                                                          
    for (uint32_t i = 0u; i < blockType.getVectorSize(); i++) {
      auto index = uint8_t(componentFromBit(block.first())) + i;
      components[index] = extractFromVector(builder, result, i);

      if (scalarType != bufferType)
        components[index] = builder.add(ir::Op::ConsumeAs(scalarType, components[index]));
    }

    readMask -= block;
  }

                           
  auto data = composite(builder,
    makeVectorType(scalarType, componentMask),
    components.data(), operand.getSwizzle(), componentMask);

  return std::make_pair(data, sparseFeedback);
}


bool ResourceMap::emitRawStructuredStore(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand,
        ir::SsaDef              elementIndex,
        ir::SsaDef              elementOffset,
        ir::SsaDef              data) {
  auto [descriptor, resource] = loadDescriptor(builder, op, operand, false);

  if (!resource)
    return false;

                                                          
  auto bufferType = resource->type.getBaseType(0u).getBaseType();
  auto dataType = builder.getOp(data).getType().getBaseType(0u).getBaseType();

  auto writeMask = operand.getWriteMask();
  std::array<ir::SsaDef, 4u> components = { };

  uint32_t srcIndex = 0u;

  for (auto c : writeMask) {
    auto dstIndex = uint8_t(componentFromBit(c));
    components[dstIndex] = extractFromVector(builder, data, srcIndex++);

    if (dataType != bufferType)
      components[dstIndex] = builder.add(ir::Op::ConsumeAs(bufferType, components[dstIndex]));
  }

                                                                          
  while (writeMask) {
    auto block = extractConsecutiveComponents(writeMask);
    auto blockAlignment = computeRawStructuredAlignment(builder, *resource, elementOffset, block);

    auto blockVector = composite(builder,
      makeVectorType(bufferType, block),
      components.data(), Swizzle::identity(), block);

    auto address = resource->kind == ir::ResourceKind::eBufferStructured
      ? m_converter.computeStructuredAddress(builder, elementIndex, elementOffset, block)
      : m_converter.computeRawAddress(builder, elementIndex, block);

    builder.add(ir::Op::BufferStore(descriptor, address, blockVector, blockAlignment));

    writeMask -= block;
  }

  return true;
}


std::pair<ir::SsaDef, const ResourceInfo*> ResourceMap::loadDescriptor(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand,
        bool                    uavCounter) {
  auto resourceInfo = getResourceInfo(builder, op, operand);

  if (!resourceInfo)
    return std::make_pair(ir::SsaDef(), resourceInfo);

  auto descriptorType = [resourceInfo, uavCounter] {
    switch (resourceInfo->regType) {
      case RegisterType::eSampler:
        return ir::ScalarType::eSampler;

      case RegisterType::eCbv:
        return ir::ScalarType::eCbv;

      case RegisterType::eResource:
        return ir::ScalarType::eSrv;

      case RegisterType::eUav:
        return uavCounter ? ir::ScalarType::eUavCounter : ir::ScalarType::eUav;

      default:
        break;
    }

    dxbc_spv_unreachable();
    return ir::ScalarType::eVoid;
  } ();

  ir::SsaDef descriptorIndex = { };

  if (m_converter.isSm51()) {
                                                                          
                                                                         
                                                         
    descriptorIndex = m_converter.loadOperandIndex(builder, op, operand, 1u);
    descriptorIndex = builder.add(ir::Op::ISub(ir::ScalarType::eU32,
        descriptorIndex, builder.makeConstant(resourceInfo->resourceIndex)));
  } else {
                                                                          
                                                                           
                        
    if (resourceInfo->resourceCount > 1u) {
      descriptorIndex = m_converter.loadOperandIndex(builder, op, operand, 0u);
      descriptorIndex = builder.add(ir::Op::ISub(ir::ScalarType::eU32,
        descriptorIndex, builder.makeConstant(resourceInfo->resourceIndex)));
    } else {
      descriptorIndex = builder.makeConstant(0u);
    }
  }

                                                                            
  auto baseDef = resourceInfo->resourceDef;

  if (uavCounter)
    baseDef = declareUavCounter(builder, *resourceInfo);

  auto def = builder.add(ir::Op::DescriptorLoad(descriptorType, baseDef, descriptorIndex));

                                                         
  if (operand.getModifiers().isNonUniform())
    builder.setOpFlags(def, ir::OpFlag::eNonUniform);

  return std::make_pair(def, resourceInfo);
}


ResourceInfo* ResourceMap::insertResourceInfo(
  const Instruction&            op,
  const Operand&                operand) {
  auto& info = m_resources.emplace_back();
  info.regType = operand.getRegisterType();
  info.regIndex = operand.getIndex(0u);

  if (m_converter.isSm51()) {
    dxbc_spv_assert(op.getImmCount());

    info.regSpace = op.getImm(op.getImmCount() - 1u).getImmediate<uint32_t>(0u);
    info.resourceIndex = operand.getIndex(1u);
    info.resourceCount = operand.getIndex(2u) + 1u;

                                                                   
                                              
    if (info.resourceCount)
       info.resourceCount -= info.resourceIndex;
  } else {
    info.resourceIndex = info.regIndex;
    info.resourceCount = 1u;
  }

  return &info;
}


ir::SsaDef ResourceMap::declareUavCounter(
        ir::Builder&            builder,
        ResourceInfo&           resource) {
  if (resource.counterDef)
    return resource.counterDef;

  resource.counterDef = builder.add(ir::Op::DclUavCounter(m_converter.getEntryPoint(), resource.resourceDef));

  if (m_converter.m_options.includeDebugNames) {
    auto name = m_converter.makeRegisterDebugName(resource.regType, resource.regIndex, WriteMask()) + "_ctr";
    builder.add(ir::Op::DebugName(resource.counterDef, name.c_str()));
  }

  return resource.counterDef;
}


void ResourceMap::emitDebugName(ir::Builder& builder, const ResourceInfo* info) {
  if (m_converter.m_options.includeDebugNames) {
    auto name = m_converter.makeRegisterDebugName(info->regType, info->regIndex, WriteMask());
    builder.add(ir::Op::DebugName(info->resourceDef, name.c_str()));
  }
}


bool ResourceMap::matchesResource(
  const Instruction&            op,
  const Operand&                operand,
  const ResourceInfo&           info) const {
  if (info.regType != operand.getRegisterType())
    return false;

  if (!hasRelativeIndexing(operand.getIndexType(0u)) && info.regIndex == operand.getIndex(0u))
    return true;

                                                                          
  if (m_converter.isSm51())
    return false;

                                                                         
                                                                    
  if (info.resourceIndex || info.resourceCount == 1u)
    return false;

  switch (info.regType) {
    case RegisterType::eSampler:
    case RegisterType::eCbv:
      return true;

    case RegisterType::eResource:
    case RegisterType::eUav: {
      auto resourceType = getResourceTypeForToken(op.getOpToken());

      if (!resourceType) {
        m_converter.logOpError(op, "No resource type tokens found");
        return false;
      }

      return info.kind == resourceType->first &&
             info.type == resourceType->second;
    };

    default:
      return false;
  }
}


void ResourceMap::rewriteSm50ResourceAccess(
        ir::Builder&            builder,
  const ResourceInfo&           oldResource,
  const ResourceInfo&           newResource) {
                                                                
  util::small_vector<ir::SsaDef, 256u> uses;

  if (oldResource.resourceDef)
    builder.getUses(oldResource.resourceDef, uses);

  if (oldResource.counterDef)
    builder.getUses(oldResource.counterDef, uses);

  for (auto use : uses) {
    auto op = builder.getOp(use);

    if (op.getOpCode() == ir::OpCode::eDescriptorLoad) {
      auto resource = builder.getOpForOperand(op, 0u).getDef();

      resource = (resource == oldResource.counterDef)
        ? newResource.counterDef
        : newResource.resourceDef;

      auto index = builder.getOpForOperand(op, 1u).getDef();
      index = builder.addBefore(use, ir::Op::IAdd(ir::ScalarType::eU32,
        index, builder.makeConstant(oldResource.resourceIndex - newResource.resourceIndex)));

      op.setOperand(0u, resource);
      op.setOperand(1u, index);

      builder.rewriteOp(use, std::move(op));
    }
  }

                        
  if (newResource.regType == RegisterType::eUav) {
    auto andFlags = ir::UavFlag::eReadOnly | ir::UavFlag::eWriteOnly;

    auto oldFlags = getUavFlags(builder, oldResource);
    auto newFlags = getUavFlags(builder, newResource);

    auto mergedFlags = oldFlags | newFlags;
    mergedFlags -= andFlags;
    mergedFlags |= andFlags & oldFlags & newFlags;

    setUavFlags(builder, newResource, mergedFlags);
  }
}


ResourceInfo* ResourceMap::declareSm50ResourceArray(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand) {
  auto resourceType = getResourceTypeForToken(op.getOpToken());

  ResourceInfo info = { };
  info.regType = operand.getRegisterType();
  info.resourceCount = determineSm50ResourceArraySize(info.regType);

  switch (info.regType) {
    case RegisterType::eSampler: {
      info.resourceDef = builder.add(ir::Op::DclSampler(
        m_converter.getEntryPoint(), 0u, 0u, info.resourceCount));

      builder.add(ir::Op::DebugName(info.resourceDef, "s"));
    } break;

    case RegisterType::eCbv: {
      info.kind = ir::ResourceKind::eBufferStructured;
      info.type = ir::Type(ir::ScalarType::eUnknown, 4u).addArrayDimension(MaxCbvSize);
      info.resourceDef = builder.add(ir::Op::DclCbv(info.type,
        m_converter.getEntryPoint(), 0u, 0u, info.resourceCount));

      builder.add(ir::Op::DebugName(info.resourceDef, "cb"));
    } break;

    case RegisterType::eResource: {
      if (!resourceType) {
        m_converter.logOpError(op, "No resource type tokens found");
        return nullptr;
      }

      info.kind = resourceType->first;
      info.type = resourceType->second;
      info.resourceDef = builder.add(ir::Op::DclSrv(info.type,
        m_converter.getEntryPoint(), 0u, 0u, info.resourceCount, info.kind));

      builder.add(ir::Op::DebugName(info.resourceDef, "t"));
    } break;

    case RegisterType::eUav: {
      if (!resourceType) {
        m_converter.logOpError(op, "No resource type tokens found");
        return nullptr;
      }

      info.kind = resourceType->first;
      info.type = resourceType->second;
      info.resourceDef = builder.add(ir::Op::DclUav(info.type,
        m_converter.getEntryPoint(), 0u, 0u, info.resourceCount, info.kind,
        ir::UavFlag::eWriteOnly | ir::UavFlag::eReadOnly));

      if (!ir::resourceIsTyped(info.kind)) {
        info.counterDef = builder.add(ir::Op::DclUavCounter(
          m_converter.getEntryPoint(), info.resourceDef));
        builder.add(ir::Op::DebugName(info.resourceDef, "u_ctr"));
      }

      builder.add(ir::Op::DebugName(info.resourceDef, "u"));
    } break;

    default:
      return nullptr;
  }

                                                               
                                                                
  bool isCbv = info.regType == RegisterType::eCbv;
  auto dstType = isCbv ? info.type.getSubType(0u) : info.type;

  for (size_t i = 0u; i < m_resources.size(); ) {
    auto& e = m_resources.at(i);
    auto srcType = isCbv ? info.type.getSubType(0u) : info.type;

    if (e.regType == info.regType &&
        e.regSpace == info.regSpace &&
        e.resourceIndex + e.resourceCount > info.resourceIndex &&
        e.resourceIndex < info.resourceIndex + info.resourceCount &&
        e.kind == info.kind && srcType == dstType) {
      rewriteSm50ResourceAccess(builder, e, info);

      e = m_resources.back();
      m_resources.pop_back();
    } else {
      i++;
    }
  }

  return &m_resources.emplace_back(info);
}


ResourceInfo* ResourceMap::getResourceInfo(
        ir::Builder&            builder,
  const Instruction&            op,
  const Operand&                operand) {
  for (auto& e : m_resources) {
    if (matchesResource(op, operand, e))
      return &e;
  }

                                                                   
                                                                  
                                                                  
  if (!m_converter.isSm51()) {
    auto info = declareSm50ResourceArray(builder, op, operand);

    if (info)
      return info;
  }

  auto name = m_converter.makeRegisterDebugName(operand.getRegisterType(), operand.getIndex(0u), WriteMask());
  Logger::err("Resource ", name, " not declared.");
  return nullptr;
}


uint32_t ResourceMap::determineSm50ResourceArraySize(
        RegisterType            type) {
  switch (type) {
    case RegisterType::eCbv:
      return Sm50CbvCount;
    case RegisterType::eSampler:
      return Sm50SamplerCount;
    case RegisterType::eResource:
      return Sm50SrvCount;
    case RegisterType::eUav:
      return Sm50UavCount;
    default:
      return 0u;
  }
}


ir::UavFlags ResourceMap::getUavFlags(
        ir::Builder&            builder,
  const ResourceInfo&           info) {
  const auto& op = builder.getOp(info.resourceDef);
  return ir::UavFlags(op.getOperand(5u));
}


void ResourceMap::setUavFlags(
        ir::Builder&            builder,
  const ResourceInfo&           info,
        ir::UavFlags            flags) {
  auto op = builder.getOp(info.resourceDef);
  op.setOperand(5u, flags);

  builder.rewriteOp(info.resourceDef, std::move(op));
}


std::optional<std::pair<ir::ResourceKind, ir::Type>> ResourceMap::getResourceTypeForToken(
  const OpToken&                tok) {
  auto resourceDim = tok.getResourceDimToken();

  if (!resourceDim)
    return std::nullopt;

  auto kind = resolveResourceDim(resourceDim.getDim());

  if (!kind)
    return std::nullopt;

  ir::Type type = { };

  switch (*kind) {
    case ir::ResourceKind::eBufferRaw: {
      type = ir::Type(ir::ScalarType::eUnknown).addArrayDimension(0u);
    } break;

    case ir::ResourceKind::eBufferStructured: {
      type = ir::Type(ir::ScalarType::eUnknown)
        .addArrayDimension(resourceDim.getStructureStride() / sizeof(uint32_t))
        .addArrayDimension(0u);
    } break;

    default: {
      auto resourceType = tok.getResourceTypeToken();

      if (!resourceType)
        return std::nullopt;

      type = resolveSampledType(resourceType.x());
    } break;
  }

  return std::make_pair(*kind, std::move(type));
}


uint32_t ResourceMap::computeRawStructuredAlignment(
        ir::Builder&            builder,
  const ResourceInfo&           resource,
        ir::SsaDef              elementOffset,
        WriteMask               components) {
                                                        
  if (!elementOffset)
    return sizeof(uint32_t);

                                                            
                                                      
  const auto& elementOp = builder.getOp(elementOffset);

  if (!elementOp.isConstant())
    return sizeof(uint32_t);

  uint32_t componentIndex = uint8_t(componentFromBit(components.first()));
  uint32_t structOffset = uint32_t(elementOp.getOperand(0u)) + componentIndex * sizeof(uint32_t);

                                                                       
                                                                       
  uint32_t structAlignment = resource.type.getSubType(0u).byteSize();
  structAlignment &= -structAlignment;
  structAlignment = std::min(structAlignment, 16u);

                                       
  uint32_t offsetAlignment = structAlignment | structOffset;
  return offsetAlignment & -offsetAlignment;
}


ir::UavFlags ResourceMap::getInitialUavFlags(
  const Instruction&            op) {
  auto flags = op.getOpToken().getUavFlags();

                                                    
                                                 
  ir::UavFlags result = ir::UavFlag::eReadOnly |
                        ir::UavFlag::eWriteOnly;

  if (flags & UavFlag::eGloballyCoherent)
    result |= ir::UavFlag::eCoherent;

  if (flags & UavFlag::eRasterizerOrdered)
    result |= ir::UavFlag::eRasterizerOrdered;

  return result;
}

}
