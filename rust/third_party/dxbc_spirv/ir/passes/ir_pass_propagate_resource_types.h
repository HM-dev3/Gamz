#pragma once

#include <optional>
#include <utility>

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_utils.h"

namespace dxbc_spv::ir {

                                 
struct PropagateResourceTypeElementInfo {
                             
  ScalarType resolvedType = ScalarType::eVoid;

                                                           
                                                             
                                           
  uint8_t accessSize = 0u;

                                                          
                                                              
  bool isAtomicallyAccessed = false;

                                                             
                                                              
                                                             
  int8_t componentIndex = -1;

                                                               
                                                              
                                                           
                                                            
  int16_t memberIndex = -1;

  bool isUsed() const {
    return resolvedType != ScalarType::eVoid;
  }
};


                                                                       
                                                                          
struct PropagateResourceTypeRewriteInfo {
                                                            
  util::small_vector<PropagateResourceTypeElementInfo, 512u> elements;

                                                          
                                      
  Type oldType = { };

                                                           
                                                           
                                                           
  Type newType = { };

                                                           
                                                           
                                                           
  uint32_t oldOuterArrayDims = 0u;

                                                              
                                                            
                                                             
                                                  
  uint32_t newOuterArrayDims = 0u;

                                                           
                                                            
                                             
  bool isAtomicallyAccessed = false;

                                                               
                                                              
                                                            
                                                                
                                                
  bool isDynamicallyIndexed = false;

                                                              
                                                               
                                     
  ScalarType fallbackType = ScalarType::eVoid;

                                                              
                                                            
                                                            
                                  
  bool isFlattened = false;

                                                            
                                                       
  uint32_t flattenedScalarCount = 0u;

                                                                
  Type getOldInnerType() const;
  Type getNewInnerType() const;

                                                           
  void processLocalLayout(bool flatten, bool allowSubDword, bool removeTrivialArrays);

                                                             
                                                             
                                                             
                                                        
  void processConstantBufferLayout(bool structured);

                                                            
                                                             
                                                            
                                                  
  void processResourceBufferLayout(bool structured);

private:

  static Type traverseType(Type t, uint32_t n);

  void normalizeElementAccess();

  void normalizeTypesTo32Bit();

  void handleLdsUnusedElements();

  void handleConstantBufferUnusedElements();

  void handleResourceBufferUnusedElements();

  bool setupLocalType();

  bool setupConstantBufferType();

  bool setupResourceBufferType();

  void setupArrayType();

  void flattenStructureType();

  void flattenTrivialArrays();

  void normalizeFinalElementTypes();

  void normalizeTrivialStructType();

  bool hasOverlappingVectorAccess() const;

  ScalarType determineCommonScalarType() const;

};


                                                                         
   
class PropagateResourceTypesPass {

public:

  struct Options {
                                                                      
                                                                      
    bool allowSubDwordScratchAndLds = true;
                                                                     
    bool flattenLds = false;
                                                                         
    bool flattenScratch = false;
                                                                    
                                                               
    bool structuredCbv = true;
                                                                    
                                                               
    bool structuredSrvUav = true;
  };

  PropagateResourceTypesPass(Builder& builder, const Options& options);

  ~PropagateResourceTypesPass();

  PropagateResourceTypesPass             (const PropagateResourceTypesPass&) = delete;
  PropagateResourceTypesPass& operator = (const PropagateResourceTypesPass&) = delete;

                                                                       
                                                                       
                                              
  void run();

                                                                           
                                                                         
                                                                             
                                                                               
  void rewritePartialVectorLoads();

                                                        
  static void runPass(Builder& builder, const Options& options);

                                         
  static void runPartialVectorLoadRewritePass(Builder& builder);

private:

  Builder&  m_builder;
  Options   m_options;

  void rewriteLoad(SsaDef def, const PropagateResourceTypeRewriteInfo& info);

  void rewriteStore(SsaDef def, const PropagateResourceTypeRewriteInfo& info);

  void rewriteAtomic(SsaDef def, const PropagateResourceTypeRewriteInfo& info);

  ScalarType getMappedType(const PropagateResourceTypeRewriteInfo& info, SsaDef address);

  SsaDef rewriteAddress(const PropagateResourceTypeRewriteInfo& info, SsaDef address, uint32_t accessVectorSize);

  SsaDef rewriteValue(SsaDef value, ScalarType type);

  SsaDef computeFlattenedScalarIndex(const PropagateResourceTypeRewriteInfo& info, SsaDef address);

  std::optional<uint32_t> extractConstantFromAddress(SsaDef address, uint32_t component) const;

  SsaDef extractIndexFromAddress(SsaDef address, uint32_t component) const;

  std::optional<uint32_t> computeDwordIndex(Type type, SsaDef address, uint32_t firstComponent);

  PropagateResourceTypeElementInfo lookupElement(const PropagateResourceTypeRewriteInfo& info, SsaDef address);

  BasicType determineAccessTypeForLoad(const Op& op);

  BasicType determineAccessTypeForStore(const Op& op);

  BasicType determineAccessTypeForAtomic(const Op& op);

  void determineElementTypeForAccess(const Op& op, PropagateResourceTypeRewriteInfo& info, BasicType accessType);

  void determineElementTypeForUses(const Op& op, PropagateResourceTypeRewriteInfo& info);

  void determineDeclarationType(const Op& op, PropagateResourceTypeRewriteInfo& info);

  void rewriteAccessOps(SsaDef def, const PropagateResourceTypeRewriteInfo& info);

  void rewriteDeclaration(SsaDef def, const PropagateResourceTypeRewriteInfo& info);

  void rewritePartialVectorLoad(const Type& type, SsaDef def);

  void rewritePartialVectorLoadsForDescriptor(const Type& type, SsaDef def);

  bool canRemoveTrivialArrays(const Op& op);

  static bool isUntypedDeclaration(const Op& op);

};

}
