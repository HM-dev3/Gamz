#pragma once

#include <utility>

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_utils.h"

namespace dxbc_spv::ir {

                                                             
  
                                                                            
                                                                            
                                                                             
                                                           
  
                                                                              
                                                                          
  
                                                                             
                                                                              
                                                                              
  
                                                                         
                                                                         
                                                    
   
class PropagateTypesPass {

public:

  PropagateTypesPass(Builder& builder);

  ~PropagateTypesPass();

  PropagateTypesPass             (const PropagateTypesPass&) = delete;
  PropagateTypesPass& operator = (const PropagateTypesPass&) = delete;

                                                                       
                                                                       
                                              
  void run();

                                                        
  static void runPass(Builder& builder);

                                                                  
  static BasicType resolveTypeForUnknownOp(BasicType opType, BasicType operandType);

private:

  Builder& m_builder;

  std::vector<SsaDef> m_opsToResolve;

  std::pair<bool, BasicType> resolveUnknownPhiSelect(const Op& op);

  SsaDef rewriteResolvedOp(const Op& op, BasicType type);

  SsaDef consumeAs(SsaDef def, BasicType type);

  BasicType inferOpType(SsaDef def);

  static ScalarType makeIntTypeSigned(ScalarType t);

  static BasicType makeIntTypeSigned(BasicType t);

};

}
