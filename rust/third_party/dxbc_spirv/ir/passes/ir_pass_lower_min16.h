#pragma once

#include "../ir.h"
#include "../ir_builder.h"

namespace dxbc_spv::ir {

                                                                    
                                                                   
  
                                                                 
                            
class LowerMin16Pass {

public:

  struct Options {
                                               
    bool enableFloat16 = true;
                                                      
                                                   
    bool enableInt16 = true;
  };

  LowerMin16Pass(Builder& builder, const Options& options);

  ~LowerMin16Pass();

  LowerMin16Pass             (const LowerMin16Pass&) = delete;
  LowerMin16Pass& operator = (const LowerMin16Pass&) = delete;

                   
  void run();

                                                        
  static void runPass(Builder& builder, const Options& options);

private:

  Builder& m_builder;

  Options m_options;

  Builder::iterator handleConstant(Builder::iterator op);

  Builder::iterator handleUndef(Builder::iterator op);

  Builder::iterator handleOp(Builder::iterator op);

  Operand convertScalarConstant(Operand srcValue, ScalarType srcType) const;

  Type resolveType(Type type) const;

  BasicType resolveBasicType(BasicType type) const;

  ScalarType resolveScalarType(ScalarType type) const;

};

}
