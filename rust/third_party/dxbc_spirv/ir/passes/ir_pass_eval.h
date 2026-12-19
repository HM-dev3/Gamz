#pragma once

#include <utility>

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_utils.h"

namespace dxbc_spv::ir {

                                                  
class EvalCompileTimePass {

public:

  EvalCompileTimePass(Builder& builder);

  ~EvalCompileTimePass();

  EvalCompileTimePass             (const EvalCompileTimePass&) = delete;
  EvalCompileTimePass& operator = (const EvalCompileTimePass&) = delete;

                   
  bool run(bool positiveOnly);

                                                        
  static bool runPass(Builder& builder, bool positiveOnly);

private:

  Builder& m_builder;

  bool evalIsSame(Builder::iterator op);

};

}
