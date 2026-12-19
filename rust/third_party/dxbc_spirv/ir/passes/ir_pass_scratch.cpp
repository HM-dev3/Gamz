#include <algorithm>

#include "ir_pass_function.h"
#include "ir_pass_scratch.h"
#include "ir_pass_ssa.h"

#include "../../util/util_log.h"

namespace dxbc_spv::ir {

CleanupScratchPass::CleanupScratchPass(Builder& builder, const Options& options)
: m_builder(builder), m_options(options) {

}


CleanupScratchPass::~CleanupScratchPass() {

}


bool CleanupScratchPass::propagateCbvScratchCopies() {
  bool feedback = false;

  if (!m_options.resolveCbvCopy && !m_options.resolveLdsCopy)
    return feedback;

  auto [a, b] = m_builder.getDeclarations();

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eDclScratch) {
      if (m_options.resolveCbvCopy)
        feedback |= promoteScratchCbvCopy(iter->getDef());
      if (m_options.resolveLdsCopy)
        feedback |= promoteScratchLdsCopy(iter->getDef());
    }
  }

  if (feedback) {
    FunctionCleanupPass::runResolveSharedTempPass(m_builder);
    SsaConstructionPass::runPass(m_builder);
  }

  return feedback;
}


bool CleanupScratchPass::runResolveCbvToScratchCopyPass(Builder& builder, const Options& options) {
  return CleanupScratchPass(builder, options).propagateCbvScratchCopies();
}


bool CleanupScratchPass::promoteConstantScratchToConstantArray() {
  bool feedback = false;

  auto [a, b] = m_builder.getDeclarations();

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eDclScratch)
      feedback |= promoteScratchToConstant(iter->getDef());
  }

  return feedback;
}


bool CleanupScratchPass::runPromoteConstantScratchToConstantArrayPass(Builder& builder, const Options& options) {
  return CleanupScratchPass(builder, options).promoteConstantScratchToConstantArray();
}


bool CleanupScratchPass::unpackArrays() {
  auto [a, b] = m_builder.getDeclarations();

  bool feedback = false;

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eDclScratch || iter->getOpCode() == OpCode::eConstant)
      feedback |= tryUnpackArray(iter->getDef());
  }

  if (feedback) {
    ir::FunctionCleanupPass::runResolveSharedTempPass(m_builder);
    ir::SsaConstructionPass::runPass(m_builder);
  }

  return feedback;
}


bool CleanupScratchPass::runUnpackArrayPass(Builder& builder, const Options& options) {
  return CleanupScratchPass(builder, options).unpackArrays();
}


bool CleanupScratchPass::enableBoundChecking() {
  bool feedback = false;

  if (!m_options.enableBoundChecking)
    return feedback;

  auto iter = m_builder.begin();

  while (iter != m_builder.getDeclarations().second) {
    if (iter->getOpCode() == OpCode::eDclScratch) {
      feedback |= boundCheckScratchArray(iter->getDef());
    } else if (iter->isConstant() && iter->getType().isArrayType()) {
      if (boundCheckConstantArray(iter->getDef())) {
        iter = rewriteBoundCheckedConstant(*iter);
        feedback = true;
        continue;
      }
    }

    ++iter;
  }

  return feedback;
}


bool CleanupScratchPass::runBoundCheckingPass(Builder& builder, const Options& options) {
  return CleanupScratchPass(builder, options).enableBoundChecking();
}


bool CleanupScratchPass::runPass(Builder& builder, const Options& options) {
  bool feedback = false;

  CleanupScratchPass instance(builder, options);
  feedback |= instance.propagateCbvScratchCopies();
  feedback |= instance.promoteConstantScratchToConstantArray();
  feedback |= instance.unpackArrays();
  feedback |= instance.enableBoundChecking();

  return feedback;
}


bool CleanupScratchPass::promoteScratchToConstant(SsaDef def) {
  auto type = m_builder.getOp(def).getType();

  if (!type.isArrayType())
    return false;

                                             
  auto [a, b] = m_builder.getUses(def);

  util::small_vector<SsaDef, 256u> loads;
  util::small_vector<SsaDef, 256u> stores;

  Op debugName = { };

  for (auto iter = a; iter != b; iter++) {
    switch (iter->getOpCode()) {
      case OpCode::eScratchLoad: {
        loads.push_back(iter->getDef());
      } break;

      case OpCode::eScratchStore: {
        const auto& index = m_builder.getOpForOperand(*iter, 1u);
        const auto& value = m_builder.getOpForOperand(*iter, 2u);

        if (!index.isConstant() || !value.isConstant())
          return false;

        stores.push_back(iter->getDef());
      } break;

      case OpCode::eDebugName: {
        debugName = *iter;
      } break;

      default:
        break;
    }
  }

                                                   
  if (!storesDominateLoads(stores.begin(), stores.end(), loads.begin(), loads.end()))
    return false;

                                                       
  Op constantOp(OpCode::eConstant, type);

  for (uint32_t i = 0u; i < type.computeFlattenedScalarCount(); i++)
    constantOp.addOperand(Operand());

  util::small_vector<bool, 1024> written(constantOp.getOperandCount());

  for (auto store : stores) {
    const auto& index = m_builder.getOpForOperand(store, 1u);
    const auto& value = m_builder.getOpForOperand(store, 2u);

    dxbc_spv_assert(index.isConstant());

                                                               
    uint32_t baseIndex = 0u;
    auto subType = type;

    for (uint32_t i = 0u; i < index.getType().getBaseType(0u).getVectorSize(); i++) {
      auto component = uint32_t(index.getOperand(i));
      baseIndex += subType.computeScalarIndex(component);
      subType = subType.getSubType(component);
    }

                                        
    for (uint32_t i = 0u; i < value.getType().computeFlattenedScalarCount(); i++) {
      if (baseIndex + i < constantOp.getOperandCount()) {
        if (written.at(baseIndex + i))
          return false;

        constantOp.setOperand(baseIndex + i, value.getOperand(i));
        written.at(baseIndex + i) = true;
      }
    }
  }

                                                                                 
  for (auto store : stores)
    m_builder.remove(store);

                                                   
  auto constantDef = m_builder.add(std::move(constantOp));

  for (auto load : loads) {
    const auto& loadOp = m_builder.getOp(load);
    const auto& index = m_builder.getOpForOperand(load, 1u);

    m_builder.rewriteOp(load, Op::ConstantLoad(
      loadOp.getType(), constantDef, index.getDef()).setFlags(loadOp.getFlags()));
  }

  if (debugName) {
    debugName.setOperand(0u, constantDef);
    m_builder.add(std::move(debugName));
  }

  return true;
}


bool CleanupScratchPass::promoteScratchCbvCopy(SsaDef def) {
  constexpr uint32_t MaxSparseSize = 32u;

                                                               
  auto type = m_builder.getOp(def).getType();

  if (!type.isArrayType() || !type.getSubType(0u).isBasicType())
    return false;

  auto baseType = type.getBaseType(0u);
  auto componentCount = baseType.getVectorSize();

                                     
  uint32_t storeMask = 0u;

                                                                             
                                                                              
                                                                               
  util::small_vector<CbvInfo, 256> storeInfos;
  auto [a, b] = m_builder.getUses(def);

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchStore) {
                                                              
      const auto& index = m_builder.getOpForOperand(*iter, 1u);
      const auto& value = m_builder.getOpForOperand(*iter, 2u);

      if (!index.isConstant())
        return false;

      uint32_t arrayIndex = uint32_t(index.getOperand(0u));

      if (arrayIndex < MaxSparseSize)
        storeMask |= 1u << arrayIndex;

      uint32_t componentIndex = 0u;

      if (index.getOperandCount() > 1u)
        componentIndex = uint32_t(index.getOperand(1u));

      dxbc_spv_assert(componentIndex < componentCount);
      auto storeIndex = arrayIndex * componentCount + componentIndex;

      if (storeIndex >= storeInfos.size())
        storeInfos.resize(storeIndex + 1u);

      auto& storeInfo = storeInfos.at(storeIndex);

                                                 
      if (storeInfo.cbv)
        return false;

                                                               
                                                
      storeInfo = getCbvCopyMapping(value);

      if (!storeInfo.cbv)
        return false;
    }
  }

  if (storeInfos.empty())
    return false;

                                                             
                                                    
  if (storeInfos.size() % componentCount)
    return false;

  CbvInfo baseStore = { };
  uint32_t baseIndex = 0u;

  if (storeMask)
    baseIndex = util::tzcnt(storeMask);

  if (baseIndex >= storeInfos.size())
    return false;

  baseStore = storeInfos.at(baseIndex);

  for (uint32_t i = 0u; i < storeInfos.size() / componentCount; i++) {
    if (storeMask && !(storeMask & (1u << i)))
      continue;

    for (uint32_t j = 0u; j < componentCount; j++) {
      const auto& currStore = storeInfos.at(j + componentCount * i);

      if (currStore.cbv != baseStore.cbv ||
          currStore.cbvIndex != baseStore.cbvIndex ||
          currStore.cbvComponent != baseStore.cbvComponent + j)
        return false;

      if (!hasConstantIndexOffset(baseStore.cbvOffset, currStore.cbvOffset, i - baseIndex))
        return false;
    }
  }

                                                               
                                                             
  util::small_vector<SsaDef, 256u> loads;
  util::small_vector<SsaDef, 256u> stores;

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchLoad)
      loads.push_back(iter->getDef());
    else if (iter->getOpCode() == OpCode::eScratchStore)
      stores.push_back(iter->getDef());
  }

  if (!storesDominateLoads(stores.begin(), stores.end(), loads.begin(), loads.end()))
    return false;

                                                          
                                                              
  auto function = emitScratchCbvFunction(def, baseStore, baseIndex, storeMask);

  for (auto load : loads) {
    const auto& loadOp = m_builder.getOp(load);
    const auto& indexOp = m_builder.getOpForOperand(loadOp, 1u);

    auto indexDef = indexOp.getDef();
    auto componentDef = SsaDef();

    if (indexOp.getType().isVectorType()) {
      indexDef = m_builder.addBefore(load, Op::CompositeExtract(ScalarType::eU32, indexOp.getDef(), m_builder.makeConstant(0u)));
      componentDef = m_builder.addBefore(load, Op::CompositeExtract(ScalarType::eU32, indexOp.getDef(), m_builder.makeConstant(1u)));
    }

    auto callType = m_builder.getOp(function).getType().getBaseType(0u);
    auto helperOp = Op::FunctionCall(callType, function).addParam(baseStore.cbvOffset).addParam(indexDef);

                                                   
    if (componentDef)
      helperOp = Op::CompositeExtract(callType.getBaseType(), m_builder.addBefore(load, std::move(helperOp)), componentDef);

                                              
    if (loadOp.getType() == helperOp.getType()) {
      if (helperOp.getType().isScalarType()) {
        helperOp = Op::ConsumeAs(loadOp.getType(), m_builder.addBefore(load, std::move(helperOp)));
      } else {
        auto helperDef = m_builder.addBefore(load, std::move(helperOp));
        helperOp = Op(OpCode::eCompositeConstruct, loadOp.getType());

        for (uint32_t i = 0u; i < loadOp.getType().getBaseType(0u).getVectorSize(); i++) {
          helperOp.addOperand(m_builder.addBefore(load, Op::ConsumeAs(loadOp.getType().getBaseType(0u).getBaseType(),
            m_builder.addBefore(load, Op::CompositeExtract(baseType.getBaseType(), helperDef, m_builder.makeConstant(i))))));
        }
      }
    }

    m_builder.rewriteOp(load, std::move(helperOp));
  }

                         
  for (auto store : stores)
    m_builder.remove(store);

  return true;
}


bool CleanupScratchPass::promoteScratchLdsCopy(SsaDef def) {
                                                                           
                                                                        
                                                                            
                                                                          
  const auto& scratch = m_builder.getOp(def);

  if (!scratch.getType().isArrayType()
   || !scratch.getType().getSubType(0u).isBasicType())
    return false;

  SsaDef ldsDef = {};

  small_vector<std::pair<SsaDef, uint32_t>, 256> ldsLoads;
  ldsLoads.resize(scratch.getType().computeFlattenedScalarCount());

  util::small_vector<SsaDef, 256u> loads;
  util::small_vector<SsaDef, 256u> stores;

  auto [a, b] = m_builder.getUses(def);

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchLoad) {
      loads.push_back(iter->getDef());
    } else if (iter->getOpCode() == OpCode::eScratchStore) {
      stores.push_back(iter->getDef());

                                            
      const auto& index = m_builder.getOpForOperand(*iter, 1u);
      const auto& value = m_builder.getOpForOperand(*iter, 2u);

      if (!index.isConstant() || value.getOpCode() != OpCode::eLdsLoad)
        return false;

                                               
      const auto& ldsVar = m_builder.getOpForOperand(value, 0u);
      const auto& ldsIndex = m_builder.getOpForOperand(value, 1u);

      if ((ldsDef && ldsDef != ldsVar.getDef()) || !ldsIndex.isConstant())
        return false;

                                                            
                                                              
      if (ldsIndex.getOperand(0u) != index.getOperand(0u))
        return false;

      if (!ldsDef) {
        ldsDef = ldsVar.getDef();

                                                             
                                                      
        if (!ldsVar.getType().isArrayType() || ldsVar.getType().getStructMemberCount() > 1u)
          return false;
      }

                                                     
      auto type = scratch.getType();

      uint32_t scalarIndex = 0u;
      uint32_t scalarCount = value.getType().computeFlattenedScalarCount();

      for (uint32_t i = 0u; i < index.getOperandCount(); i++) {
        auto member = uint32_t(index.getOperand(i));
        scalarIndex += type.computeScalarIndex(member);
        type = type.getSubType(member);
      }

      for (uint32_t i = 0; i < scalarCount; i++) {
        ldsLoads.at(scalarIndex + i) = std::make_pair(
          value.getDef(), scalarCount > 1 ? i : ~0u);
      }
    }
  }

  if (loads.empty() || stores.empty())
    return false;

                                                                            
  uint32_t scalarCount = scratch.getType().getSubType(0u).computeFlattenedScalarCount();
  uint32_t arraySize = scratch.getType().getArraySize(0);

  for (uint32_t c = 0u; c < scalarCount; c++) {
    const auto& load0 = ldsLoads.at(c);

    for (uint32_t e = 1u; e < arraySize; e++) {
      const auto& load1 = ldsLoads.at(e * scalarCount + c);

                                                                           
      if ((!load0.first) != (!load1.first) || (load0.second != load1.second))
        return false;

      if (!load0.first)
        continue;

                                                                                 
      const auto& idx0 = m_builder.getOpForOperand(load0.first, 1u);
      const auto& idx1 = m_builder.getOpForOperand(load1.first, 1u);

      dxbc_spv_assert(idx0.isConstant() && idx1.isConstant());

      if (idx0.getOperandCount() != idx1.getOperandCount())
        return false;

      for (uint32_t i = 1u; i < idx0.getOperandCount(); i++) {
        if (idx0.getOperand(i) != idx1.getOperand(i))
          return false;
      }
    }
  }

                                             
  if (!storesDominateLoads(stores.begin(), stores.end(), loads.begin(), loads.end()))
    return false;

                                                                           
                                                                           
                                                                            
                                      
    
                                                                          
                                                                         
                  
  const auto& entryPoint = m_builder.getOpForOperand(scratch, 0u);

  auto tmpVar = m_builder.add(Op::DclTmp(ScalarType::eU64, entryPoint.getDef()));

  for (uint32_t i = 0u; i < entryPoint.getFirstLiteralOperandIndex(); i++) {
    auto iter = ++m_builder.iter(m_builder.getOpForOperand(entryPoint, i).getDef());
    dxbc_spv_assert(iter->getOpCode() == OpCode::eLabel);

    m_builder.addAfter(iter->getDef(), Op::TmpStore(tmpVar, m_builder.makeConstant(uint64_t(0u))));
  }

  small_vector<SsaDef, 256> versionBumps;

  for (auto iter = m_builder.getCode().first; iter != m_builder.getCode().second; iter++) {
    switch (iter->getOpCode()) {
      case OpCode::eLdsStore:
      case OpCode::eLdsAtomic: {
        if (m_builder.getOpForOperand(*iter, 0u).getDef() == ldsDef)
          versionBumps.push_back(iter->getDef());
      } break;

      case OpCode::eBarrier: {
        auto memFlags = MemoryTypeFlags(iter->getOperand(2u));

        if (memFlags & MemoryType::eLds)
          versionBumps.push_back(iter->getDef());
      } break;

      default:
        break;
    }
  }

  for (auto bump : versionBumps) {
    m_builder.addBefore(bump, Op::TmpStore(tmpVar,
      m_builder.addBefore(bump, Op::IAdd(ScalarType::eU64,
        m_builder.addBefore(bump, Op::TmpLoad(ScalarType::eU64, tmpVar)),
        m_builder.makeConstant(uint64_t(1u))))));
  }

                                                                        
  Op isSameOp = Op::EvalIsSame(ScalarType::eBool);

  for (const auto& ldsLoad : ldsLoads) {
    if (ldsLoad.first) {
      isSameOp.addOperand(m_builder.addBefore(ldsLoad.first,
        Op::TmpLoad(ScalarType::eU64, tmpVar)));
    }
  }

                                          
  for (auto load : loads) {
    const auto& loadOp = m_builder.getOp(load);
    dxbc_spv_assert(loadOp.getType().isBasicType());

                                                                 
    auto ldsVersionCond = m_builder.addBefore(load, Op(isSameOp).addOperand(
      m_builder.addBefore(load, Op::TmpLoad(ScalarType::eU64, tmpVar))));

                                                                         
    const auto& indexOp = m_builder.getOpForOperand(loadOp, 1u);

    uint32_t componentIndex = 0u;
    uint32_t componentCount = loadOp.getType().getBaseType(0u).getVectorSize();

    SsaDef baseAddress = indexOp.getDef();

    if (indexOp.isConstant()) {
      if (indexOp.getOperandCount() > 1u)
        componentIndex = uint32_t(indexOp.getOperand(1u));

      baseAddress = m_builder.makeConstant(uint32_t(indexOp.getOperand(0u)));
    } else if (indexOp.getType().isVectorType()) {
      dxbc_spv_assert(indexOp.getOpCode() == OpCode::eCompositeConstruct);
      baseAddress = m_builder.getOpForOperand(indexOp, 0u).getDef();

      const auto& componentOp = m_builder.getOpForOperand(indexOp, 1u);
      dxbc_spv_assert(componentOp.isConstant());

      componentIndex = uint32_t(componentOp.getOperand(0u));
    }

                                                                     
                                                                      
    auto inBoundsCond = m_builder.addBefore(load, Op::ULt(ScalarType::eBool,
      baseAddress, m_builder.makeConstant(scratch.getType().getArraySize(0))));

                                                    
    Op newLoadOp(OpCode::eCompositeConstruct, loadOp.getType());
    auto loadType = loadOp.getType().getBaseType(0u).getBaseType();

    for (uint32_t i = 0u; i < componentCount; i++) {
      Op newAddressOp = Op::CompositeConstruct(Type(), baseAddress);

      const auto& ldsLoadInfo = ldsLoads.at(componentIndex + i);

      if (!ldsLoadInfo.first) {
        newLoadOp.addOperand(m_builder.makeUndef(loadType));
        continue;
      }

      const auto& ldsLoadOp = m_builder.getOp(ldsLoadInfo.first);
      const auto& ldsIndex = m_builder.getOpForOperand(ldsLoadOp, 1u);
      dxbc_spv_assert(ldsIndex.isConstant());

      for (uint32_t i = 1u; i < ldsIndex.getOperandCount(); i++)
        newAddressOp.addOperand(m_builder.makeConstant(uint32_t(ldsIndex.getOperand(i))));

      if (ldsLoadInfo.second != ~0u)
        newAddressOp.addOperand(m_builder.makeConstant(ldsLoadInfo.second));

      newAddressOp.setType(BasicType(ScalarType::eU32, newAddressOp.getOperandCount()));

      SsaDef newAddress = baseAddress;

      if (newAddressOp.getType().isVectorType())
        newAddress = m_builder.addBefore(load, std::move(newAddressOp));

                         
      auto newLdsLoad = m_builder.addBefore(load, Op::LdsLoad(loadType, ldsDef, newAddress));
      newLdsLoad = m_builder.addBefore(load, Op::Select(
        loadType, inBoundsCond, newLdsLoad, m_builder.makeConstantZero(loadType)));

                                      
      auto newScratchAddress = baseAddress;

      if (scratch.getType().isVectorType()) {
        newScratchAddress = m_builder.addBefore(load, Op::CompositeConstruct(
          BasicType(ScalarType::eU32, 2u), baseAddress, m_builder.makeConstant(componentIndex + i)));
      }

      auto newScratchLoad = m_builder.addBefore(load, Op::ScratchLoad(loadType, def, newScratchAddress));

                                           
      newLoadOp.addOperand(m_builder.addBefore(load, Op::Select(
        loadType, ldsVersionCond, newLdsLoad, newScratchLoad)));
    }

                                         
    SsaDef newLoad = SsaDef(newLoadOp.getOperand(0u));

    if (componentCount > 1u)
      newLoad = m_builder.addBefore(load, std::move(newLoadOp));

    m_builder.rewriteDef(load, newLoad);
  }

  return true;
}


CleanupScratchPass::CbvInfo CleanupScratchPass::getCbvCopyMapping(const Op& op) {
                                                                    
  if (op.getOpCode() == OpCode::eConsumeAs)
    return getCbvCopyMapping(m_builder.getOpForOperand(op, 0u));

                                                             
                                         
  if (op.getOpCode() == OpCode::eCompositeExtract) {
    auto mapping = getCbvCopyMapping(m_builder.getOpForOperand(op, 0u));

    if (mapping.cbv) {
      const auto& indexOp = m_builder.getOpForOperand(op, 1u);
      mapping.cbvComponent += uint32_t(indexOp.getOperand(0u));
    }

    return mapping;
  }

  if (op.getOpCode() == OpCode::eBufferLoad) {
                               
    const auto& cbvDescriptor = m_builder.getOpForOperand(op, 0u);

    if (cbvDescriptor.getType() != ScalarType::eCbv)
      return CbvInfo();

                                                                             
    const auto& cbv = m_builder.getOpForOperand(cbvDescriptor, 0u);
    dxbc_spv_assert(cbv.getOpCode() == OpCode::eDclCbv);

    if (!cbv.getType().isArrayType() ||
        !cbv.getType().getSubType(0u).isBasicType())
      return CbvInfo();

    const auto& cbvOffset = m_builder.getOpForOperand(op, 1u);

    CbvInfo result = { };
    result.cbv = cbv.getDef();
    result.cbvIndex = m_builder.getOpForOperand(cbvDescriptor, 1u).getDef();

    if (cbvOffset.getType().isScalarType()) {
      result.cbvOffset = cbvOffset.getDef();
      result.cbvComponent = 0u;
      return result;
    } else if (cbvOffset.isConstant()) {
      result.cbvOffset = m_builder.makeConstant(uint32_t(cbvOffset.getOperand(0u)));
      result.cbvComponent = uint32_t(cbvOffset.getOperand(1u));
      return result;
    } else if (cbvOffset.getOpCode() == OpCode::eCompositeConstruct) {
      result.cbvOffset = m_builder.getOpForOperand(cbvOffset, 0u).getDef();
      result.cbvComponent = uint32_t(m_builder.getOpForOperand(cbvOffset, 1u).getOperand(0u));
      return result;
    } else {
      return CbvInfo();
    }
  }

                   
  return CbvInfo();
}


SsaDef CleanupScratchPass::emitScratchCbvFunction(SsaDef def, const CbvInfo& baseStore, uint32_t baseIndex, uint32_t storeMask) {
  auto type = m_builder.getOp(def).getType();
  auto baseType = type.getBaseType(0u);
  auto componentCount = baseType.getVectorSize();

                                          
  bool isSparse = util::tzcnt(storeMask + 1u) < type.getArraySize(0u);

                                                            
  auto ref = m_builder.getCode().first->getDef();

  if (baseType.isUnknownType())
    baseType = BasicType(ScalarType::eU32, componentCount);

  auto paramBase = m_builder.add(Op::DclParam(ScalarType::eU32));
  m_builder.add(Op::DebugName(paramBase, "base"));

  auto paramIndex = m_builder.add(Op::DclParam(ScalarType::eU32));
  m_builder.add(Op::DebugName(paramIndex, "index"));

  auto function = m_builder.addBefore(ref, Op::Function(baseType).addParam(paramBase).addParam(paramIndex));
  m_builder.add(Op::DebugName(function, getScratchCbvFunctionName(def).c_str()));

  m_builder.setCursor(function);
  m_builder.add(Op::Label());

                                                                       
  auto base = m_builder.add(Op::ParamLoad(ScalarType::eU32, function, paramBase));
  auto index = m_builder.add(Op::ParamLoad(ScalarType::eU32, function, paramIndex));
  auto isInBounds = m_builder.makeConstant(true);

  if (m_options.enableBoundChecking) {
    isInBounds = m_builder.add(Op::BAnd(ScalarType::eBool, isInBounds,
      m_builder.add(Op::ULt(ScalarType::eBool, index, m_builder.makeConstant(type.getArraySize(0u))))));
  }

  if (isSparse) {
    isInBounds = m_builder.add(Op::BAnd(ScalarType::eBool, isInBounds,
      m_builder.add(Op::INe(ScalarType::eBool, m_builder.makeConstant(0u),
        m_builder.add(Op::UBitExtract(ScalarType::eU32, m_builder.makeConstant(storeMask), index, m_builder.makeConstant(1u)))))));
  }

                                                     
  auto cbvType = m_builder.getOp(baseStore.cbv).getType().getBaseType(0u);

  auto descriptor = m_builder.add(Op::DescriptorLoad(ScalarType::eCbv, baseStore.cbv, baseStore.cbvIndex));
  auto address = m_builder.add(Op::IAdd(ScalarType::eU32, base, index));

  if (baseIndex)
    address = m_builder.add(Op::ISub(ScalarType::eU32, address, m_builder.makeConstant(baseIndex)));

  auto vector = m_builder.add(Op::BufferLoad(cbvType, descriptor, address, cbvType.byteAlignment()));

                                                                                    
  util::small_vector<SsaDef, 4u> scalars;

  for (uint32_t i = 0u; i < componentCount; i++) {
    auto& scalar = scalars.emplace_back();
    scalar = m_builder.add(Op::CompositeExtract(cbvType.getBaseType(),
      vector, m_builder.makeConstant(baseStore.cbvComponent + i)));

    if (cbvType.getBaseType() != baseType.getBaseType())
      scalar = m_builder.add(Op::ConsumeAs(baseType.getBaseType(), scalar));

    scalar = m_builder.add(Op::Select(baseType.getBaseType(),
      isInBounds, scalar, m_builder.makeConstantZero(baseType.getBaseType())));
  }

  if (componentCount == 1u) {
    m_builder.add(Op::Return(baseType, scalars.at(0u)));
  } else {
    Op vectorOp(OpCode::eCompositeConstruct, baseType);

    for (auto s : scalars)
      vectorOp.addOperand(s);

    m_builder.add(Op::Return(baseType, m_builder.add(std::move(vectorOp))));
  }

  m_builder.add(Op::FunctionEnd());
  return function;
}


bool CleanupScratchPass::boundCheckScratchArray(SsaDef def) {
  const auto& scratchOp = m_builder.getOp(def);

  util::small_vector<SsaDef, 256u> uses;
  m_builder.getUses(def, uses);

  bool hasBoundCheck = false;

  for (auto use : uses) {
    auto useOp = m_builder.getOp(use);

    if (useOp.getFlags() & OpFlag::eInBounds)
      continue;

    if (useOp.getOpCode() != OpCode::eScratchLoad &&
        useOp.getOpCode() != OpCode::eScratchStore)
      continue;

                                                                
    const auto& indexOp = m_builder.getOpForOperand(useOp, 1u);

    auto indexType = indexOp.getType().getBaseType(0u);
    auto arrayDims = std::min(scratchOp.getType().getArrayDimensions(), indexType.getVectorSize());

    bool isInBoundsConstant = true;

    for (uint32_t i = 0u; i < arrayDims; i++) {
      auto size = scratchOp.getType().getArraySize(scratchOp.getType().getArrayDimensions() - i - 1u);
      isInBoundsConstant = isInBoundsConstant && indexOp.isConstant() && uint32_t(indexOp.getOperand(i)) < size;
    }

    if (isInBoundsConstant)
      continue;

    if (useOp.getOpCode() == OpCode::eScratchStore) {
                                                                                 
      SsaDef inBoundsCond = m_builder.makeConstant(true);

      for (uint32_t i = 0u; i < arrayDims; i++) {
        auto size = scratchOp.getType().getArraySize(scratchOp.getType().getArrayDimensions() - i - 1u);
        auto indexDef = indexOp.getDef();

        if (indexType.isVector()) {
          indexDef = m_builder.addBefore(use, Op::CompositeExtract(
            indexType.getBaseType(), indexDef, m_builder.makeConstant(i)));
        }

        inBoundsCond = m_builder.addBefore(use, Op::BAnd(ScalarType::eBool, inBoundsCond,
          m_builder.addBefore(use, Op::ULt(ScalarType::eBool, indexDef, m_builder.makeConstant(size)))));
      }

                                                                    
                                                                    
      auto block = findContainingBlock(m_builder, use);

      auto mergeLabel = m_builder.addAfter(use, m_builder.getOp(block));
      m_builder.addBefore(mergeLabel, Op::Branch(mergeLabel));

      auto branchLabel = m_builder.addBefore(use, Op::Label());
      m_builder.addBefore(branchLabel, Op::BranchConditional(inBoundsCond, branchLabel, mergeLabel));
      m_builder.rewriteOp(block, Op::LabelSelection(mergeLabel));

                                                                            
      rewriteBlockInPhiUses(m_builder, block, mergeLabel);
    } else {
      SsaDef inBoundsCond = m_builder.makeConstant(true);

                                                                  
                                                                
      Op compositeOp(OpCode::eCompositeConstruct, indexOp.getType());

      for (uint32_t i = 0u; i < indexType.getVectorSize(); i++) {
        auto size = scratchOp.getType().getArraySize(scratchOp.getType().getArrayDimensions() - i - 1u);
        auto scalar = indexOp.getDef();

        if (indexType.isVector()) {
          scalar = m_builder.addBefore(use, Op::CompositeExtract(
            indexType.getBaseType(), indexOp.getDef(), m_builder.makeConstant(i)));
        }

        if (i < arrayDims) {
          auto oldScalar = scalar;

          scalar = m_builder.addBefore(use, Op::UMin(indexType.getBaseType(),
            oldScalar, m_builder.makeConstant(size - 1u)));

                                                              
                                                              
          inBoundsCond = m_builder.addBefore(use, Op::BAnd(ScalarType::eBool, inBoundsCond,
            m_builder.addBefore(use, Op::IEq(ScalarType::eBool, oldScalar, scalar))));
        }

        compositeOp.addOperand(scalar);
      }

      auto newIndex = SsaDef(compositeOp.getOperand(0u));

      if (indexType.isVector())
        newIndex = m_builder.addBefore(use, std::move(compositeOp));

      useOp.setFlags(useOp.getFlags() | OpFlag::eInBounds);
      useOp.setOperand(1u, newIndex);

                                              
      auto newLoad = m_builder.addBefore(use, useOp);

      m_builder.rewriteOp(use, Op::Select(useOp.getType(),
        inBoundsCond, newLoad, m_builder.makeConstantZero(useOp.getType())));
    }

    hasBoundCheck = true;
  }

  return hasBoundCheck;
}


bool CleanupScratchPass::boundCheckConstantArray(SsaDef def) {
  const auto& constantOp = m_builder.getOp(def);

  util::small_vector<SsaDef, 256u> uses;
  m_builder.getUses(def, uses);

  bool feedback = false;

  for (auto use : uses) {
    auto useOp = m_builder.getOp(use);

    if (useOp.getOpCode() != OpCode::eConstantLoad
     || (useOp.getFlags() & OpFlag::eInBounds))
      continue;

                                                                            
    const auto& indexOp = m_builder.getOpForOperand(useOp, 1u);
    auto indexType = indexOp.getType().getBaseType(0u);

    uint32_t dims = std::min(constantOp.getType().getArrayDimensions(), indexType.getVectorSize());

    util::small_vector<SsaDef, 4u> indexDefs;

    for (uint32_t i = 0u; i < dims; i++) {
      auto size = constantOp.getType().getArraySize(constantOp.getType().getArrayDimensions() - i - 1u);

      auto& indexDef = indexDefs.emplace_back();
      indexDef = indexOp.getDef();

      if (indexType.isVector()) {
        indexDef = m_builder.addBefore(use, Op::CompositeExtract(
          indexType.getBaseType(), indexDef, m_builder.makeConstant(i)));
      }

      indexDef = m_builder.addBefore(use,
        Op::UMin(indexType.getBaseType(), indexDef, m_builder.makeConstant(size)));
    }

    for (uint32_t i = dims; i < indexType.getVectorSize(); i++) {
      indexDefs.push_back(m_builder.addBefore(use,
        Op::CompositeExtract(indexType.getBaseType(), indexOp.getDef(), m_builder.makeConstant(i))));
    }

                                
    auto newIndex = indexDefs.front();

    if (indexType.isVector()) {
      Op newIndexOp(OpCode::eCompositeConstruct, indexType);

      for (auto s : indexDefs)
        newIndexOp.addOperand(s);

      newIndex = m_builder.addBefore(use, std::move(newIndexOp));
    }

    useOp.setFlags(useOp.getFlags() | OpFlag::eInBounds);
    useOp.setOperand(1u, newIndex);

    m_builder.rewriteOp(use, std::move(useOp));

    feedback = true;
  }

  return feedback;
}


Builder::iterator CleanupScratchPass::rewriteBoundCheckedConstant(const Op& op) {
                                                                   
  Type type = op.getType();
  Type baseType = type;

  for (uint32_t i = 0u; i < type.getArrayDimensions(); i++)
    baseType = baseType.getSubType(0u);

  uint32_t scalarCount = baseType.computeFlattenedScalarCount();
  uint32_t scalarIndex = 0u;

                                                                      
                                                                   
  util::small_vector<uint32_t, Type::MaxArrayDimensions> idx(type.getArrayDimensions());

  Op newConstant(OpCode::eConstant, Type());

  while (true) {
                                                 
                                                 
    bool copy = true;

    for (size_t i = 0u; i < idx.size(); i++) {
      if (idx.at(i) == type.getArraySize(i))
        copy = false;
    }

                               
    if (copy) {
      for (uint32_t i = 0u; i < scalarCount; i++)
        newConstant.addOperand(op.getOperand(scalarIndex++));
    } else {
      for (uint32_t i = 0u; i < scalarCount; i++)
        newConstant.addOperand(Operand());
    }

                                                               
                                                                
                     
    size_t dim = 0u;

    while (dim < idx.size() && (++idx.at(dim) > type.getArraySize(dim)))
      idx.at(dim++) = 0u;

    if (dim == idx.size())
      break;
  }

                                                        
  for (uint32_t i = 0u; i < type.getArrayDimensions(); i++)
    type.setArraySize(i, type.getArraySize(i) + 1u);

  newConstant.setType(type);

  return m_builder.iter(m_builder.rewriteDef(op.getDef(),
    m_builder.add(std::move(newConstant))));
}


SsaDef CleanupScratchPass::extractCbvArrayIndex(const Op& op) {
  if (op.getType().isScalarType())
    return op.getDef();

  if (op.isConstant())
    return m_builder.makeConstant(uint32_t(op.getOperand(0u)));

  if (op.getOpCode() == OpCode::eCompositeConstruct)
    return SsaDef(op.getOperand(0u));

  return SsaDef();
}


SsaDef CleanupScratchPass::extractCbvComponent(const Op& op) {
  if (op.getType().isScalarType())
    return SsaDef();

  dxbc_spv_assert(op.getType().isVectorType());

  if (op.isConstant())
    return m_builder.makeConstant(uint32_t(op.getOperand(1u)));

  dxbc_spv_assert(op.getOpCode() == OpCode::eCompositeConstruct);
  return SsaDef(op.getOperand(1u));
}


bool CleanupScratchPass::hasConstantIndexOffset(SsaDef baseIndex, SsaDef index, uint32_t offset) const {
  const auto& baseOp = m_builder.getOp(baseIndex);
  const auto& testOp = m_builder.getOp(index);

  auto [baseRelative, baseAbsolute] = extractBaseAndOffset(baseOp);
  auto [testRelative, testAbsolute] = extractBaseAndOffset(testOp);

  if (testRelative == baseIndex && testAbsolute == offset)
    return true;

  if (testRelative == baseRelative && testAbsolute == baseAbsolute + offset)
    return true;

  return false;
}


bool CleanupScratchPass::tryUnpackArray(SsaDef def) {
  const auto& arrayOp = m_builder.getOp(def);

  if (!arrayOp.getType().isArrayType())
    return false;

  auto arraySize = arrayOp.getType().getArraySize(0u);

  bool hasDynamicLoads = !allLoadIndicesConstant(def);
  bool hasDynamicStores = !allStoreIndicesConstant(def);

  uint32_t maxSize = 0u;

  if (hasDynamicLoads || hasDynamicStores) {
    if (m_options.unpackSmallArrays) {
      if (arrayOp.isConstant()) {
        maxSize = m_options.maxUnpackedConstantArraySize;
      } else {
        maxSize = hasDynamicStores
          ? m_options.maxUnpackedDynamicStoreArraySize
          : m_options.maxUnpackedDynamicLoadArraySize;
      }
    }
  } else if (m_options.unpackConstantIndexedArrays) {
    maxSize = -1u;
  }

  if (arraySize > maxSize)
    return false;

                                                             
                                                         
  if (!m_functionsForDef.getMaxValidDef())
    determineFunctionForDefs();

  SsaDef accessFunction = { };

  auto [a, b] = m_builder.getUses(def);

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchLoad ||
        iter->getOpCode() == OpCode::eScratchStore) {
      auto function = m_functionsForDef.at(iter->getDef());

      if (!accessFunction)
        accessFunction = function;

      if (accessFunction != function)
        return false;
    }
  }

  return unpackArray(def);
}


bool CleanupScratchPass::unpackArray(SsaDef def) {
  const auto& arrayOp = m_builder.getOp(def);

                                                           
  if (!arrayOp.getType().isArrayType() ||
      !arrayOp.getType().getSubType(0u).isBasicType())
    return false;

  auto arraySize = arrayOp.getType().getArraySize(0u);
  auto baseType = arrayOp.getType().getBaseType(0u);

  util::small_vector<SsaDef, 256u> temps;

  if (!arrayOp.isConstant()) {
    temps.resize(arraySize * baseType.getVectorSize());

    for (size_t i = 0u; i < temps.size(); i++)
      temps.at(i) = m_builder.add(Op::DclTmp(baseType.getBaseType(), SsaDef(arrayOp.getOperand(0u))));
  }

                                                                           
                                                                              
                                                               
  util::small_vector<SsaDef, 256u> uses;
  m_builder.getUses(def, uses);

  for (auto use : uses) {
    const auto& useOp = m_builder.getOp(use);

    switch (useOp.getOpCode()) {
      case OpCode::eConstantLoad: {
        rewriteConstantLoadToSelect(useOp);
      } break;

      case OpCode::eScratchLoad: {
        rewriteScratchLoadToTemp(useOp, temps.size(), temps.data());
      } break;

      case OpCode::eScratchStore: {
        rewriteScratchStoreToTemp(useOp, temps.size(), temps.data());
      } break;

      default:
        break;
    }
  }

  return true;
}


void CleanupScratchPass::rewriteConstantLoadToSelect(const Op& loadOp) {
  const auto& constantOp = m_builder.getOpForOperand(loadOp, 0u);
  const auto& indexOp = m_builder.getOpForOperand(loadOp, 1u);

  auto arraySize = constantOp.getType().computeTopLevelMemberCount();
  auto scalarCount = constantOp.getType().getSubType(0u).computeFlattenedScalarCount();
  auto indexInfo = extractConstantIndex(indexOp);

                                                                       
                                                                          
  if (!indexInfo.indexDef) {
    Op loadConstant(OpCode::eConstant, loadOp.getType());

    for (uint32_t i = 0u; i < loadOp.getType().computeFlattenedScalarCount(); i++)
      loadConstant.addOperand(uint64_t(constantOp.getOperand(scalarCount * indexInfo.index + indexInfo.component + i)));

    m_builder.rewriteDef(loadOp.getDef(), m_builder.add(std::move(loadConstant)));
  } else {
    util::small_vector<SsaDef, 4u> constituents;

    for (uint32_t i = 0u; i < loadOp.getType().computeFlattenedScalarCount(); i++) {
      util::small_vector<EqualRange, 64u> ranges = { };
      bool emitZeroCase = !(loadOp.getFlags() & OpFlag::eInBounds);

      for (uint32_t j = 0u; j < arraySize; j++) {
        auto operand = uint64_t(constantOp.getOperand(scalarCount * j + indexInfo.component + i));

        if (!operand) {
                                                
          emitZeroCase = true;
        } else {
          bool found = false;

          for (auto& e : ranges) {
            if ((found = (e.value == operand && e.index + e.count == j))) {
              e.count++;
              break;
            }
          }

          if (!found) {
            auto& e = ranges.emplace_back();
            e.value = operand;
            e.index = j;
            e.count = 1u;
          }
        }
      }

                                                                      
                                                          
      std::sort(ranges.begin(), ranges.end(), [] (const EqualRange& a, const EqualRange& b) {
        if (a.value != b.value)
          return a.value < b.value;
        return a.index < b.index;
      });

                                           
      auto type = loadOp.getType().resolveFlattenedType(i);
      auto& scalar = constituents.emplace_back();

      if (emitZeroCase)
        scalar = m_builder.makeConstantZero(type);

                                                                           
      for (const auto& e : ranges) {
        auto value = m_builder.add(Op(OpCode::eConstant, type).addOperand(e.value));

        if (scalar) {
          SsaDef cond = { };

          if (e.count > 1u) {
            cond = m_builder.addBefore(loadOp.getDef(), Op::BAnd(ScalarType::eBool,
              m_builder.addBefore(loadOp.getDef(), Op::UGe(ScalarType::eBool, indexInfo.indexDef, m_builder.makeConstant(e.index))),
              m_builder.addBefore(loadOp.getDef(), Op::ULt(ScalarType::eBool, indexInfo.indexDef, m_builder.makeConstant(e.index + e.count)))));
          } else {
            cond = m_builder.addBefore(loadOp.getDef(), Op::IEq(ScalarType::eBool, indexInfo.indexDef, m_builder.makeConstant(e.index)));
          }

          scalar = m_builder.addBefore(loadOp.getDef(), Op::Select(type, cond, value, scalar));
        } else {
          scalar = value;
        }
      }
    }

                                      
    if (constituents.size() > 1u) {
      Op compositeOp(OpCode::eCompositeConstruct, loadOp.getType());

      for (auto s : constituents)
        compositeOp.addOperand(s);

      m_builder.rewriteOp(loadOp.getDef(), std::move(compositeOp));
    } else {
      m_builder.rewriteDef(loadOp.getDef(), constituents.front());
    }
  }
}


void CleanupScratchPass::rewriteScratchLoadToTemp(const Op& loadOp, size_t tempCount, const SsaDef* temps) {
  (void)tempCount;

  dxbc_spv_assert(loadOp.getType().isBasicType());

  const auto& scratchOp = m_builder.getOpForOperand(loadOp, 0u);
  const auto& indexOp = m_builder.getOpForOperand(loadOp, 1u);

  auto scratchType = scratchOp.getType().getBaseType(0u);
  auto valueType = loadOp.getType().getBaseType(0u);
  auto indexInfo = extractConstantIndex(indexOp);

  util::small_vector<SsaDef, 4u> scalars;

  if (!indexInfo.indexDef) {
                                                    
    for (uint32_t c = 0u; c < valueType.getVectorSize(); c++) {
      auto tempIndex = indexInfo.index * scratchType.getVectorSize() + indexInfo.component + c;
      dxbc_spv_assert(tempIndex < tempCount);

      scalars.push_back(m_builder.addBefore(loadOp.getDef(),
        Op::TmpLoad(valueType.getBaseType(), temps[tempIndex])));
    }
  } else {
    if (m_options.enableBoundChecking && !(loadOp.getFlags() & OpFlag::eInBounds)) {
                                                                       
      for (uint32_t c = 0u; c < valueType.getVectorSize(); c++)
        scalars.push_back(m_builder.makeConstantZero(valueType.getBaseType()));
    }

    for (uint32_t a = 0u; a < scratchOp.getType().getArraySize(0u); a++) {
      auto indexCond = m_builder.addBefore(loadOp.getDef(),
        Op::IEq(ScalarType::eBool, indexInfo.indexDef, m_builder.makeConstant(a)));

      for (uint32_t c = 0u; c < valueType.getVectorSize(); c++) {
        auto tempIndex = a * scratchType.getVectorSize() + indexInfo.component + c;
        dxbc_spv_assert(tempIndex < tempCount);

        auto tempValue = m_builder.addBefore(loadOp.getDef(),
          Op::TmpLoad(valueType.getBaseType(), temps[tempIndex]));

        auto& scalar = scalars.at(c);

        if (scalar) {
          scalar = m_builder.addBefore(loadOp.getDef(),
            Op::Select(valueType.getBaseType(), indexCond, tempValue, scalar));
        } else {
          scalar = tempValue;
        }
      }
    }
  }

                                    
  if (valueType.isVector()) {
    Op compositeOp(OpCode::eCompositeConstruct, valueType);

    for (auto s : scalars)
      compositeOp.addOperand(s);

    m_builder.rewriteOp(loadOp.getDef(), std::move(compositeOp));
  } else {
    m_builder.rewriteDef(loadOp.getDef(), scalars.front());
  }
}


void CleanupScratchPass::rewriteScratchStoreToTemp(const Op& storeOp, size_t tempCount, const SsaDef* temps) {
  (void)tempCount;

  const auto& scratchOp = m_builder.getOpForOperand(storeOp, 0u);
  const auto& indexOp = m_builder.getOpForOperand(storeOp, 1u);
  const auto& valueOp = m_builder.getOpForOperand(storeOp, 2u);
  dxbc_spv_assert(valueOp.getType().isBasicType());

  auto scratchType = scratchOp.getType().getBaseType(0u);
  auto valueType = valueOp.getType().getBaseType(0u);
  auto indexInfo = extractConstantIndex(indexOp);

                                                      
  util::small_vector<SsaDef, 4u> scalars;

  for (uint32_t c = 0u; c < valueType.getVectorSize(); c++) {
    auto& scalar = scalars.emplace_back();
    scalar = valueOp.getDef();

    if (valueType.isVector()) {
      scalar = m_builder.addBefore(storeOp.getDef(), Op::CompositeExtract(
        scratchType.getBaseType(), scalar, m_builder.makeConstant(c)));
    }
  }

  if (!indexInfo.indexDef) {
                                                     
    for (uint32_t c = 0u; c < valueType.getVectorSize(); c++) {
      auto tempIndex = indexInfo.index * scratchType.getVectorSize() + indexInfo.component + c;
      dxbc_spv_assert(tempIndex < tempCount);

      m_builder.addBefore(storeOp.getDef(), Op::TmpStore(temps[tempIndex], scalars.at(c)));
    }
  } else {
                                                                        
    for (uint32_t a = 0u; a < scratchOp.getType().getArraySize(0u); a++) {
      auto indexCond = m_builder.addBefore(storeOp.getDef(),
        Op::IEq(ScalarType::eBool, indexInfo.indexDef, m_builder.makeConstant(a)));

      for (uint32_t c = 0u; c < valueType.getVectorSize(); c++) {
        auto tempIndex = a * scratchType.getVectorSize() + indexInfo.component + c;
        dxbc_spv_assert(tempIndex < tempCount);

        auto tempValue = m_builder.addBefore(storeOp.getDef(),
          Op::TmpLoad(scratchType.getBaseType(), temps[tempIndex]));

        tempValue = m_builder.addBefore(storeOp.getDef(),
          Op::Select(scratchType.getBaseType(), indexCond, scalars.at(c), tempValue));

        m_builder.addBefore(storeOp.getDef(),
          Op::TmpStore(temps[tempIndex], tempValue));
      }
    }
  }

  m_builder.remove(storeOp.getDef());
}


void CleanupScratchPass::determineFunctionForDefs() {
  m_functionsForDef.ensure(m_builder.getMaxValidDef());

  auto [a, b] = m_builder.getCode();
  SsaDef function = { };

  for (auto iter = a; iter != b; iter++) {
    switch (iter->getOpCode()) {
      case OpCode::eFunction: {
        function = iter->getDef();
        m_functionsForDef.at(iter->getDef()) = function;
      } break;

      case OpCode::eFunctionEnd: {
        m_functionsForDef.at(iter->getDef()) = function;
        function = SsaDef();
      } break;

      default:
        m_functionsForDef.at(iter->getDef()) = function;
    }
  }
}


std::pair<SsaDef, uint64_t> CleanupScratchPass::extractBaseAndOffset(const Op& op) const {
  dxbc_spv_assert(op.getType().isScalarType());

  if (op.isConstant())
    return std::make_pair(SsaDef(), uint64_t(op.getOperand(0u)));

  if (op.getOpCode() == OpCode::eIAdd) {
    const auto& a = m_builder.getOpForOperand(op, 0u);
    const auto& b = m_builder.getOpForOperand(op, 0u);

    auto [aBase, aOffset] = extractBaseAndOffset(a);
    auto [bBase, bOffset] = extractBaseAndOffset(b);

    if (!aBase || !bBase)
      return std::make_pair(aBase ? aBase : bBase, aOffset + bOffset);
  }

  return std::make_pair(op.getDef(), uint64_t(0u));
}


std::string CleanupScratchPass::getScratchCbvFunctionName(SsaDef def) const {
  std::stringstream str;
  str << "load_";

  auto [a, b] = m_builder.getUses(def);
  bool foundDebugName = false;

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eDebugName) {
      str << iter->getLiteralString(iter->getFirstLiteralOperandIndex());
      foundDebugName = true;
      break;
    }
  }

  if (!foundDebugName)
    str << "scratch";

  str << "_cbv";
  return str.str();
}


bool CleanupScratchPass::allStoreIndicesConstant(SsaDef def) const {
  auto [a, b] = m_builder.getUses(def);

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchStore) {
      const auto& index = m_builder.getOpForOperand(*iter, 1u);

      if (!isConstantIndex(index))
        return false;
    }
  }

  return true;
}


bool CleanupScratchPass::allLoadIndicesConstant(SsaDef def) const {
  auto [a, b] = m_builder.getUses(def);

  for (auto iter = a; iter != b; iter++) {
    if (iter->getOpCode() == OpCode::eScratchLoad ||
        iter->getOpCode() == OpCode::eConstantLoad) {
      const auto& index = m_builder.getOpForOperand(*iter, 1u);

      if (!isConstantIndex(index))
        return false;
    }
  }

  return true;
}


bool CleanupScratchPass::isConstantIndex(const Op& op) const {
  if (op.isConstant())
    return true;

  if (op.getOpCode() == OpCode::eCompositeConstruct) {
    const auto& a = m_builder.getOpForOperand(op, 0u);
    const auto& b = m_builder.getOpForOperand(op, 1u);

    return a.isConstant() && b.isConstant();
  }

  return false;
}


CleanupScratchPass::IndexInfo CleanupScratchPass::extractConstantIndex(const Op& op) const {
  if (op.isConstant()) {
    IndexInfo result = { };
    result.index = uint32_t(op.getOperand(0u));
    result.component = uint32_t(op.getOperand(1u));
    return result;
  }

  if (op.getOpCode() == OpCode::eCompositeConstruct) {
    const auto& a = m_builder.getOpForOperand(op, 0u);
    const auto& b = m_builder.getOpForOperand(op, 1u);
    dxbc_spv_assert(b.isConstant());

    IndexInfo result = { };
    result.index = a.isConstant() ? uint32_t(a.getOperand(0u)) : 0u;
    result.indexDef = a.isConstant() ? SsaDef() : a.getDef();
    result.component = uint32_t(b.getOperand(0u));
    return result;
  }

  dxbc_spv_assert(op.getType().isScalarType());

  IndexInfo result = { };
  result.indexDef = op.getDef();
  return result;
}


bool CleanupScratchPass::storesDominateLoads(const SsaDef* storeA, const SsaDef* storeB, const SsaDef* loadA, const SsaDef* loadB) const {
  DominanceGraph dominance(m_builder);

  for (auto i = storeA; i != storeB; i++) {
    for (auto j = loadA; j != loadB; j++) {
      if (!dominance.defDominates(*i, *j))
        return false;
    }
  }

  return true;
}

}
