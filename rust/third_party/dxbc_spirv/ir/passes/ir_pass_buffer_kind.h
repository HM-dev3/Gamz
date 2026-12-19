#pragma once

#include "../ir.h"
#include "../ir_builder.h"

namespace dxbc_spv::ir {

                                                                                  
                                                                                    
                                                         
   
class ConvertBufferKindPass {

public:

  struct Options {
                                          
    bool useTypedForRaw = false;
                                                               
                                                           
    bool useTypedForStructured = false;
                                                             
    bool useTypedForSparseFeedback = false;
                                                                             
                                                                                
    bool useRawForTypedAtomic = false;
                                                         
    bool forceFormatForTypedUavRead = false;
                                                                         
                                                                          
                                                                      
    uint32_t minStructureAlignment = 0u;
  };

  ConvertBufferKindPass(Builder& builder, const Options& options);

  ~ConvertBufferKindPass();

  ConvertBufferKindPass             (const ConvertBufferKindPass&) = delete;
  ConvertBufferKindPass& operator = (const ConvertBufferKindPass&) = delete;

                                                                      
                                                                         
  void run();

                                                        
  static void runPass(Builder& builder, const Options& options);

private:

  ir::Builder&  m_builder;
  Options       m_options;

  void forceFormatForTypedUavLoad(SsaDef def);

  void convertTypedToRaw(SsaDef def);

  void convertRawStructuredToTyped(SsaDef def);

  void convertRawStructuredBufferLoadToTyped(SsaDef use, const Type& resourceType);

  void convertRawStructuredBufferStoreToTyped(SsaDef use, const Type& resourceType);

  void convertRawStructuredBufferAtomicToTyped(SsaDef use, const Type& resourceType);

  void convertRawStructuredBufferQueryToTyped(SsaDef use, const Type& resourceType);

  void convertTypedBufferLoadToRaw(SsaDef use);

  void convertTypedBufferStoreToRaw(SsaDef use);

  SsaDef flattenAddress(Type type, SsaDef ref, SsaDef address) const;

  template<typename Fn>
  void forEachResourceUse(SsaDef def, const Fn& fn);

  bool shouldConvertToTypedBuffer(SsaDef def) const;

  bool shouldConvertToRawBuffer(SsaDef def) const;

  bool resourceHasSparseFeedbackLoads(SsaDef def) const;

  uint32_t getConstantAddress(SsaDef address, uint32_t component) const;

  SsaDef extractFromVector(SsaDef ref, SsaDef vector, uint32_t component) const;

};

}
