#pragma once

#include <utility>

#include "../ir.h"
#include "../ir_builder.h"

#include "../../util/util_small_vector.h"

namespace dxbc_spv::ir {

                                                                  
  
                                                                  
                                           
class LowerConsumePass {

public:

  LowerConsumePass(Builder& builder);

  ~LowerConsumePass();

  LowerConsumePass             (const LowerConsumePass&) = delete;
  LowerConsumePass& operator = (const LowerConsumePass&) = delete;

                                                        
                           
  void lowerConsume();

                                                       
                                               
  bool resolveCastChains();

                                        
  std::pair<bool, SsaDef> resolveCastChain(SsaDef def);

                                            
  static void runLowerConsumePass(Builder& builder);

                                               
                                          
  static bool runResolveCastChainsPass(Builder& builder);

private:

  Builder& m_builder;

  std::pair<bool, Builder::iterator> handleCastChain(Builder::iterator op);

  Builder::iterator handleConsume(Builder::iterator op);

  Builder::iterator handleCast(Builder::iterator op);

  Builder::iterator handleConvert(Builder::iterator op);

};

}
