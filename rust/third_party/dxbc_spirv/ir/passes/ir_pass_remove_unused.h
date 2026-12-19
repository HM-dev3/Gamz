#pragma once

#include <iostream>

#include "../ir.h"
#include "../ir_builder.h"

#include "../../util/util_small_vector.h"

namespace dxbc_spv::ir {

                                       
  
                                                                        
                                                                         
                                                
  
                                                                            
                       
class RemoveUnusedPass {

public:

  RemoveUnusedPass(Builder& builder);

  ~RemoveUnusedPass();

  RemoveUnusedPass             (const RemoveUnusedPass&) = delete;
  RemoveUnusedPass& operator = (const RemoveUnusedPass&) = delete;

                   
  void run();

                                                                     
  void removeUnusedFloatModes();

                                                        
  static void runPass(Builder& builder);

                                                         
  static void runRemoveUnusedFloatModePass(Builder& builder);

private:

  Builder& m_builder;

  small_vector<std::pair<ir::SsaDef, bool>, 64u> m_functionsWithSideEffects;

  bool canRemoveVariable(const Op& op) const;

  bool canRemoveOp(const Op& op) const;

  void removeOp(SsaDef def);

  bool functionHasSideEffects(const Op& op) const;

  bool hasSideEffect(const Op& op) const;

};

}
